import { useEffect, useRef, useState } from "react";
import { marked } from "marked";
import {
	type ConversationSummary,
	type DeckTemplateInfo,
	deleteConversation,
	getDeckTemplate,
	resetDeckTemplate,
	uploadDeckTemplate,
	listConversations,
	openConversation,
	renameConversation,
	type ReminderState,
	getParentUpdateEnabled,
	getReminderState,
	setParentUpdateEnabled,
	sendTestReminder,
	streamChat,
	turnOffReminders,
	turnOnReminders,
} from "./chatStream";
import { SunflowerIcon } from "./SunflowerIcon";
import { canDictate, canReadAloud, readAloud, spokenText, startDictation, stopReading } from "./voice";

/**
 * Chat + viewer shell — see docs/technical-spec.md §1 and product-spec.md
 * §3's "Visual style" note (2026-08-09) — plus a sidebar of past chats
 * (decisions-log 2026-12-10), a slide-over drawer opened from the header.
 *
 * The viewer pane has no independent navigation of its own by design. It
 * renders whatever page the agent's tools produced most recently in this
 * chat; tapping a topic or lesson link re-asks for it in chat.
 *
 * Prototype note: markdown/HTML is rendered via `dangerouslySetInnerHTML`
 * without sanitization. Fine for a single trusted user on a private
 * network, since the content only comes from our own model's output.
 */

interface ChatMessage {
	role: "user" | "assistant";
	text: string;
	viewer?: string | null;
	/** ISO time the message was sent (Jen's) or finished (the assistant's). */
	at: string;
}

type ConnectionStatus = "connected" | "offline";

const CURRENT_CHAT_KEY = "currentConversationId";
/** Chat pane width as a percentage of the two panes, remembered per device. */
const CHAT_WIDTH_KEY = "chatWidthPercent";
const MIN_CHAT_WIDTH = 25;
const MAX_CHAT_WIDTH = 75;

function clampChatWidth(percent: number): number {
	return Math.min(MAX_CHAT_WIDTH, Math.max(MIN_CHAT_WIDTH, Math.round(percent)));
}
const EMPTY_VIEWER =
	"<p><em>Ask something in chat. This pane shows whatever the assistant last showed you.</em></p>";

function escapeHtml(text: string): string {
	return text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}

// A message for parents (```parent-notice in the reply, see SystemPrompt) shows as
// a card that opens WhatsApp with the text filled in; Jen picks the group and sends.
marked.use({
	renderer: {
		code({ text, lang }) {
			if (lang !== "parent-notice") return false;
			return `<div class="parent-notice">
<div class="parent-notice-label">Message for parents</div>
<div class="parent-notice-text">${escapeHtml(text)}</div>
<div class="parent-notice-actions">
<a class="parent-notice-share" href="https://wa.me/?text=${encodeURIComponent(text)}" target="_blank" rel="noopener">Share to WhatsApp</a>
<button type="button" class="parent-notice-copy">Copy</button>
</div>
</div>`;
		},
	},
});

function renderMarkdown(markdown: string): string {
	return marked.parse(markdown, { async: false }) as string;
}

/** Copies text, also on the plain-http address where the Clipboard API is missing. */
async function copyText(text: string): Promise<void> {
	if (navigator.clipboard && window.isSecureContext) {
		await navigator.clipboard.writeText(text);
		return;
	}
	const area = document.createElement("textarea");
	area.value = text;
	area.style.position = "fixed";
	area.style.opacity = "0";
	document.body.appendChild(area);
	area.select();
	document.execCommand("copy");
	area.remove();
}

const REMINDER_NOTES: Record<ReminderState, string> = {
	on: "Phone reminder is on for this device.",
	off: "Get a reminder on this device when it's ready.",
	denied: "Notifications are blocked for this app. Allow them in the device's Settings, then come back here.",
	"add-to-home-screen":
		"On iPad or iPhone, add this app to your Home Screen first (Share, then Add to Home Screen) and open it from there.",
	"needs-secure-address": "Phone reminders need the app's secure (https) address. The update still appears in your chats.",
};

const TIME = new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit" });
const DAY = new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", month: "short" });
const DAY_AND_YEAR = new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric" });

/** "Today 14:32", "Yesterday 09:10", "Mon 7 Dec 14:32", or "7 Dec 2025 14:32" in another year. */
function messageTime(iso: string): string {
	const date = new Date(iso);
	const startOfToday = new Date();
	startOfToday.setHours(0, 0, 0, 0);
	const startOfDate = new Date(date);
	startOfDate.setHours(0, 0, 0, 0);
	const daysAgo = Math.round((startOfToday.getTime() - startOfDate.getTime()) / 86_400_000);
	const day =
		daysAgo === 0
			? "Today"
			: daysAgo === 1
				? "Yesterday"
				: date.getFullYear() === startOfToday.getFullYear()
					? DAY.format(date)
					: DAY_AND_YEAR.format(date);
	return `${day} ${TIME.format(date)}`;
}

/** Groups chats like ChatGPT's sidebar: Today, Yesterday, Previous 7 days, Older. */
function groupLabel(updatedAt: string): string {
	const startOfToday = new Date();
	startOfToday.setHours(0, 0, 0, 0);
	const days = (startOfToday.getTime() - new Date(updatedAt).getTime()) / 86_400_000;
	if (days <= 0) return "Today";
	if (days <= 1) return "Yesterday";
	if (days <= 7) return "Previous 7 days";
	return "Older";
}

function App() {
	const [conversationId, setConversationId] = useState<string | null>(null);
	const [messages, setMessages] = useState<ChatMessage[]>([]);
	const [status, setStatus] = useState<string | null>(null);
	const [viewerHtml, setViewerHtml] = useState<string>(EMPTY_VIEWER);
	const [draft, setDraft] = useState("");
	const [sending, setSending] = useState(false);
	const [connectionStatus, setConnectionStatus] = useState<ConnectionStatus>("connected");
	const [chats, setChats] = useState<ConversationSummary[]>([]);
	const [sidebarOpen, setSidebarOpen] = useState(false);
	// Phones only: whether the viewer sheet is showing (wider screens always show the pane).
	const [viewerOpen, setViewerOpen] = useState(false);
	const chatLogRef = useRef<HTMLDivElement>(null);
	const panesRef = useRef<HTMLDivElement>(null);
	const [chatWidth, setChatWidth] = useState(() =>
		clampChatWidth(Number(localStorage.getItem(CHAT_WIDTH_KEY)) || 50),
	);
	const [resizing, setResizing] = useState(false);

	function resizeTo(percent: number) {
		const width = clampChatWidth(percent);
		setChatWidth(width);
		localStorage.setItem(CHAT_WIDTH_KEY, String(width));
	}

	function handleDividerPointerDown(event: React.PointerEvent<HTMLDivElement>) {
		event.preventDefault();
		event.currentTarget.setPointerCapture(event.pointerId);
		setResizing(true);
	}

	function handleDividerPointerMove(event: React.PointerEvent<HTMLDivElement>) {
		const panes = panesRef.current;
		if (!resizing || !panes) return;
		const box = panes.getBoundingClientRect();
		resizeTo(((event.clientX - box.left) / box.width) * 100);
	}

	function handleDividerKeyDown(event: React.KeyboardEvent<HTMLDivElement>) {
		const step = event.shiftKey ? 10 : 2;
		if (event.key === "ArrowLeft") resizeTo(chatWidth - step);
		else if (event.key === "ArrowRight") resizeTo(chatWidth + step);
		else if (event.key === "Home") resizeTo(MIN_CHAT_WIDTH);
		else if (event.key === "End") resizeTo(MAX_CHAT_WIDTH);
		else return;
		event.preventDefault();
	}
	const [deckTemplate, setDeckTemplate] = useState<DeckTemplateInfo | null>(null);
	const [templateMessage, setTemplateMessage] = useState<string | null>(null);
	const templateInputRef = useRef<HTMLInputElement>(null);
	const [parentUpdateOn, setParentUpdateOn] = useState<boolean | null>(null);
	const [reminders, setReminders] = useState<ReminderState | null>(null);
	const stopDictationRef = useRef<(() => void) | null>(null);
	const [listening, setListening] = useState(false);
	const [voiceProblem, setVoiceProblem] = useState<string | null>(null);
	/** Index of the reply being read aloud, if any. */
	const [readingIndex, setReadingIndex] = useState<number | null>(null);

	function toggleDictation() {
		if (listening) {
			stopDictationRef.current?.();
			return;
		}
		const before = draft.trim();
		setVoiceProblem(null);
		setListening(true);
		stopDictationRef.current = startDictation(
			(heard) => setDraft(before ? `${before} ${heard.trimStart()}` : heard.trimStart()),
			(problem) => {
				stopDictationRef.current = null;
				setListening(false);
				if (problem) setVoiceProblem(problem);
			},
		);
	}

	function toggleReading(index: number, text: string) {
		if (readingIndex === index) {
			stopReading();
			setReadingIndex(null);
			return;
		}
		setReadingIndex(index);
		readAloud(spokenText(renderMarkdown(text)), () =>
			setReadingIndex((current) => (current === index ? null : current)),
		);
	}
	const [reminderMessage, setReminderMessage] = useState<string | null>(null);

	async function changeReminders(action: () => Promise<ReminderState>) {
		setReminderMessage(null);
		try {
			setReminders(await action());
		} catch (err) {
			setReminderMessage((err as Error).message);
		}
	}

	async function handleTestReminder() {
		const delivered = await sendTestReminder();
		setReminderMessage(delivered > 0 ? "Sent. It should appear in a few seconds." : "No device received it.");
	}

	async function handleTemplateFile(event: React.ChangeEvent<HTMLInputElement>) {
		const file = event.target.files?.[0];
		event.target.value = "";
		if (!file) return;
		setTemplateMessage("Uploading…");
		try {
			setDeckTemplate(await uploadDeckTemplate(file));
			setTemplateMessage("New decks will use this template.");
		} catch (err) {
			setTemplateMessage((err as Error).message);
		}
	}

	async function handleTemplateReset() {
		if (!window.confirm("Go back to the plain built-in template for new decks?")) return;
		setDeckTemplate(await resetDeckTemplate());
		setTemplateMessage(null);
	}

	async function refreshChats() {
		try {
			setChats(await listConversations());
			setConnectionStatus("connected");
		} catch {
			setConnectionStatus("offline");
		}
	}

	async function loadChat(id: string) {
		try {
			const chat = await openConversation(id);
			stopReading();
			setReadingIndex(null);
			setConversationId(chat.id);
			setMessages(chat.messages);
			const lastViewer = [...chat.messages].reverse().find((m) => m.viewer)?.viewer;
			setViewerHtml(lastViewer ? renderMarkdown(lastViewer) : EMPTY_VIEWER);
			localStorage.setItem(CURRENT_CHAT_KEY, chat.id);
		} catch {
			localStorage.removeItem(CURRENT_CHAT_KEY);
			startNewChat();
		}
	}

	function startNewChat() {
		stopReading();
		setReadingIndex(null);
		setConversationId(null);
		setMessages([]);
		setViewerHtml(EMPTY_VIEWER);
		setViewerOpen(false);
		localStorage.removeItem(CURRENT_CHAT_KEY);
	}

	useEffect(() => {
		void refreshChats();
		getDeckTemplate().then(setDeckTemplate, () => undefined);
		getParentUpdateEnabled().then(setParentUpdateOn, () => undefined);
		getReminderState().then(setReminders, () => setReminders("needs-secure-address"));
		// Tapping the Sunday reminder opens the app at /?chat=<id>.
		const fromLink = new URLSearchParams(window.location.search).get("chat");
		if (fromLink) window.history.replaceState(null, "", "/");
		const saved = fromLink ?? localStorage.getItem(CURRENT_CHAT_KEY);
		if (saved) void loadChat(saved);
	}, []);

	useEffect(() => {
		chatLogRef.current?.scrollTo({ top: chatLogRef.current.scrollHeight });
	}, [messages, status]);

	async function sendMessage(message: string) {
		if (!message || sending) return;
		setSending(true);
		const now = new Date().toISOString();
		setMessages((prev) => [
			...prev,
			{ role: "user", text: message, at: now },
			{ role: "assistant", text: "", at: now },
		]);
		setStatus("Thinking it through…");

		const appendToReply = (text: string) =>
			setMessages((prev) => {
				const next = [...prev];
				const last = next[next.length - 1];
				next[next.length - 1] = { ...last, text: last.text + text, at: new Date().toISOString() };
				return next;
			});

		await streamChat(conversationId, message, {
			onConversation: (id) => {
				setConnectionStatus("connected");
				setConversationId(id);
				localStorage.setItem(CURRENT_CHAT_KEY, id);
			},
			onStatus: (text) => setStatus(text),
			onDelta: (text) => {
				setStatus(null);
				appendToReply(text);
			},
			onViewer: (markdown) => {
				setViewerHtml(renderMarkdown(markdown));
				setViewerOpen(true);
			},
			onTitle: () => void refreshChats(),
			onError: (text) => {
				setConnectionStatus("offline");
				appendToReply(`\n\n⚠️ ${text}`);
			},
		});

		setStatus(null);
		setSending(false);
		void refreshChats();
	}

	function handleSend(event: React.FormEvent) {
		event.preventDefault();
		const message = draft.trim();
		if (!message) return;
		stopDictationRef.current?.();
		setDraft("");
		void sendMessage(message);
	}

	function handleChatClick(event: React.MouseEvent<HTMLDivElement>) {
		const button = (event.target as HTMLElement).closest<HTMLButtonElement>(".parent-notice-copy");
		const text = button?.closest(".parent-notice")?.querySelector(".parent-notice-text")?.textContent;
		if (!button || text == null) return;
		void copyText(text).then(() => {
			button.textContent = "Copied";
			setTimeout(() => (button.textContent = "Copy"), 2000);
		});
	}

	function handleViewerClick(event: React.MouseEvent<HTMLDivElement>) {
		const link = (event.target as HTMLElement).closest("a");
		if (!link) return;
		const match = (link.getAttribute("href") ?? "").match(/^app:(topic|lesson):(.+)$/);
		if (!match) return;
		event.preventDefault();
		setViewerOpen(false);
		const [, kind, id] = match;
		void sendMessage(`Show me the ${kind} with id ${id}.`);
	}

	async function handleRename(chat: ConversationSummary) {
		const title = window.prompt("Rename this chat", chat.title);
		if (!title || !title.trim()) return;
		await renameConversation(chat.id, title.trim());
		void refreshChats();
	}

	async function handleDelete(chat: ConversationSummary) {
		if (!window.confirm(`Delete "${chat.title}"? This can't be undone.`)) return;
		await deleteConversation(chat.id);
		if (chat.id === conversationId) startNewChat();
		void refreshChats();
	}

	let lastGroup = "";

	return (
		<div className="app-shell">
			<header className="app-header">
				<div className="header-left">
					<button
						type="button"
						className="icon-button"
						aria-label="Past chats"
						onClick={() => setSidebarOpen((open) => !open)}
					>
						☰
					</button>
					<span className="app-title">Teaching assistant</span>
				</div>
				<div className="header-left">
					{viewerHtml !== EMPTY_VIEWER && (
						<button type="button" className="viewer-button" onClick={() => setViewerOpen(true)}>
							View
						</button>
					)}
					<span className={`connection-status connection-status-${connectionStatus}`}>
						<span className="connection-dot" />
						<span className="connection-label">
							{connectionStatus === "connected" ? "Connected" : "Offline"}
						</span>
					</span>
				</div>
			</header>

			<div className="app-body">
				{sidebarOpen && <div className="sidebar-backdrop" onClick={() => setSidebarOpen(false)} />}
				<nav className={`sidebar ${sidebarOpen ? "sidebar-open" : ""}`} aria-label="Past chats">
					<button
						type="button"
						className="new-chat-button"
						onClick={() => {
							startNewChat();
							setSidebarOpen(false);
						}}
					>
						+ New chat
					</button>
					<ul className="chat-list">
						{chats.map((chat) => {
							const group = groupLabel(chat.updatedAt);
							const header = group !== lastGroup ? group : null;
							lastGroup = group;
							return (
								<li key={chat.id}>
									{header && <div className="chat-group">{header}</div>}
									<div className={`chat-item ${chat.id === conversationId ? "chat-item-active" : ""}`}>
										<button
											type="button"
											className="chat-item-title"
											onClick={() => {
												void loadChat(chat.id);
												setSidebarOpen(false);
											}}
										>
											{chat.title}
										</button>
										<button
											type="button"
											className="chat-item-action"
											aria-label="Rename"
											onClick={() => void handleRename(chat)}
										>
											✎
										</button>
										<button
											type="button"
											className="chat-item-action"
											aria-label="Delete"
											onClick={() => void handleDelete(chat)}
										>
											🗑
										</button>
									</div>
								</li>
							);
						})}
						{chats.length === 0 && <li className="chat-group">No past chats yet</li>}
					</ul>
					<section className="template-panel" aria-label="Slide template">
						<div className="chat-group">Slide template</div>
						<div className="template-name">{deckTemplate?.filename ?? "…"}</div>
						<div className="template-actions">
							<a href="/api/deck-template/file" download>
								Download
							</a>
							<button type="button" onClick={() => templateInputRef.current?.click()}>
								Replace…
							</button>
							{deckTemplate && !deckTemplate.builtIn && (
								<button type="button" onClick={() => void handleTemplateReset()}>
									Use plain
								</button>
							)}
						</div>
						{templateMessage && <div className="template-message">{templateMessage}</div>}
						<input
							ref={templateInputRef}
							type="file"
							accept=".pptx,application/vnd.openxmlformats-officedocument.presentationml.presentation"
							hidden
							onChange={(event) => void handleTemplateFile(event)}
						/>
					</section>
					<section className="template-panel reminder-panel" aria-label="Sunday parent update">
						<div className="chat-group">Sunday parent update</div>
						{parentUpdateOn !== null && (
							<label className="switch-row">
								<input
									type="checkbox"
									checked={parentUpdateOn}
									onChange={(event) =>
										void setParentUpdateEnabled(event.target.checked).then(setParentUpdateOn)
									}
								/>
								<span>Draft the week's WhatsApp update every Sunday at 7pm</span>
							</label>
						)}
						{parentUpdateOn && reminders && (
							<>
								<div className="template-message">{REMINDER_NOTES[reminders]}</div>
								{(reminders === "on" || reminders === "off") && (
									<div className="template-actions">
										{reminders === "off" ? (
											<button type="button" onClick={() => void changeReminders(turnOnReminders)}>
												Turn on reminder
											</button>
										) : (
											<>
												<button type="button" onClick={() => void handleTestReminder()}>
													Send a test
												</button>
												<button type="button" onClick={() => void changeReminders(turnOffReminders)}>
													Turn off reminder
												</button>
											</>
										)}
									</div>
								)}
								{reminderMessage && <div className="template-message">{reminderMessage}</div>}
							</>
						)}
					</section>
				</nav>

				<div
					ref={panesRef}
					className={`app-panes ${resizing ? "app-panes-resizing" : ""}`}
					style={{ "--chat-width": `${chatWidth}%` } as React.CSSProperties}
				>
					<section className="pane pane-chat" aria-label="Chat">
						<div className="chat-log" ref={chatLogRef} onClick={handleChatClick}>
							{messages.map((message, index) =>
								message.role === "user" || message.text ? (
									<div key={index} className={`chat-message chat-message-${message.role}`}>
										{message.role === "user" ? (
											<div className="chat-bubble chat-bubble-user">{message.text}</div>
										) : (
											<div
												className="chat-bubble chat-bubble-assistant"
												dangerouslySetInnerHTML={{ __html: renderMarkdown(message.text) }}
											/>
										)}
										<div className="chat-meta">
											<time className="chat-time" dateTime={message.at}>
												{messageTime(message.at)}
											</time>
											{canReadAloud &&
												message.role === "assistant" &&
												!(sending && index === messages.length - 1) && (
													<button
														type="button"
														className={`read-aloud ${readingIndex === index ? "read-aloud-on" : ""}`}
														aria-label={readingIndex === index ? "Stop reading" : "Read aloud"}
														title={readingIndex === index ? "Stop reading" : "Read aloud"}
														onClick={() => toggleReading(index, message.text)}
													>
														{readingIndex === index ? "■ Stop" : "🔊 Read aloud"}
													</button>
												)}
										</div>
									</div>
								) : null,
							)}
							{status && (
								<div className="chat-status">
									<span className="chat-status-dot" />
									{status}
								</div>
							)}
						</div>
						{voiceProblem && <div className="voice-problem">{voiceProblem}</div>}
						<form className="chat-input" onSubmit={handleSend}>
							<input
								type="text"
								value={draft}
								onChange={(event) => setDraft(event.target.value)}
								placeholder={listening ? "Listening… tap the mic again to stop" : "Let's plan a rainforest topic for term 3..."}
								disabled={sending}
							/>
							{canDictate && (
								<button
									type="button"
									className={`mic-button ${listening ? "mic-button-on" : ""}`}
									onClick={toggleDictation}
									disabled={sending}
									aria-label={listening ? "Stop listening" : "Speak your message"}
									aria-pressed={listening}
									title={listening ? "Stop listening" : "Speak your message"}
								>
									<svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
										<rect x="9" y="3" width="6" height="11" rx="3" fill="currentColor" />
										<path d="M6 11a6 6 0 0 0 12 0M12 17v4M9 21h6" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
									</svg>
								</button>
							)}
							<button type="submit" className="send-button" disabled={sending || !draft.trim()} aria-label="Send">
								<SunflowerIcon />
							</button>
						</form>
					</section>

					<div
						className={`pane-divider ${resizing ? "pane-divider-dragging" : ""}`}
						role="separator"
						aria-orientation="vertical"
						aria-label="Resize chat and viewer"
						aria-valuemin={MIN_CHAT_WIDTH}
						aria-valuemax={MAX_CHAT_WIDTH}
						aria-valuenow={chatWidth}
						tabIndex={0}
						title="Drag to resize. Double-click to reset."
						onPointerDown={handleDividerPointerDown}
						onPointerMove={handleDividerPointerMove}
						onPointerUp={() => setResizing(false)}
						onPointerCancel={() => setResizing(false)}
						onDoubleClick={() => resizeTo(50)}
						onKeyDown={handleDividerKeyDown}
					/>

					<section
						className={`pane pane-viewer ${viewerOpen ? "viewer-open" : ""}`}
						aria-label="Viewer"
						onClick={handleViewerClick}
					>
						<button type="button" className="viewer-close" onClick={() => setViewerOpen(false)}>
							Done
						</button>
						<div className="calendar-scroll" dangerouslySetInnerHTML={{ __html: viewerHtml }} />
					</section>
				</div>
			</div>
		</div>
	);
}

export default App;
