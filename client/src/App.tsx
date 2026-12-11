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
	streamChat,
} from "./chatStream";
import { SunflowerIcon } from "./SunflowerIcon";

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
const EMPTY_VIEWER =
	"<p><em>Ask something in chat. This pane shows whatever the assistant last showed you.</em></p>";

function renderMarkdown(markdown: string): string {
	return marked.parse(markdown, { async: false }) as string;
}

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
	const [deckTemplate, setDeckTemplate] = useState<DeckTemplateInfo | null>(null);
	const [templateMessage, setTemplateMessage] = useState<string | null>(null);
	const templateInputRef = useRef<HTMLInputElement>(null);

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
		setConversationId(null);
		setMessages([]);
		setViewerHtml(EMPTY_VIEWER);
		setViewerOpen(false);
		localStorage.removeItem(CURRENT_CHAT_KEY);
	}

	useEffect(() => {
		void refreshChats();
		getDeckTemplate().then(setDeckTemplate, () => undefined);
		const saved = localStorage.getItem(CURRENT_CHAT_KEY);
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
		setDraft("");
		void sendMessage(message);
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
				</nav>

				<div className="app-panes">
					<section className="pane pane-chat" aria-label="Chat">
						<div className="chat-log" ref={chatLogRef}>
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
										<time className="chat-time" dateTime={message.at}>
											{messageTime(message.at)}
										</time>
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
						<form className="chat-input" onSubmit={handleSend}>
							<input
								type="text"
								value={draft}
								onChange={(event) => setDraft(event.target.value)}
								placeholder="Let's plan a rainforest topic for term 3..."
								disabled={sending}
							/>
							<button type="submit" className="send-button" disabled={sending || !draft.trim()} aria-label="Send">
								<SunflowerIcon />
							</button>
						</form>
					</section>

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
