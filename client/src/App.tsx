import { useRef, useState } from "react";
import { marked } from "marked";
import { streamChat } from "./chatStream";
import { SunflowerIcon } from "./SunflowerIcon";

/**
 * Chat + viewer shell — see docs/technical-spec.md §1 and product-spec.md
 * §3's "Visual style" note (2026-08-09).
 *
 * The viewer pane has no independent navigation of its own by design: no
 * tabs, no lesson-list/calendar browsing UI. It only ever renders whatever
 * document the agent's last chat turn produced (via a `list_topics` /
 * `render_topic_detail` / `render_lesson_detail` / `render_week_calendar`
 * tool call — see §5), styled with the eyebrow/title/chip/pill/chevron
 * classes defined in App.css — the server emits the structural HTML,
 * this shell just supplies the CSS for it (see CurriculumService's
 * rendering methods for why: raw HTML for chrome, plain markdown for
 * free-text content, so marked can still parse the latter as markdown).
 *
 * Prototype note: markdown/HTML is rendered via `dangerouslySetInnerHTML`
 * without sanitization. Fine for now — the content only ever comes from
 * our own model's tool output, driven by Jen's own conversation — but
 * should get a sanitizer (e.g. DOMPurify) before this is exposed any more
 * broadly than a single trusted user on a private network.
 */

interface ChatMessage {
	role: "user" | "assistant" | "status";
	text: string;
}

type ConnectionStatus = "connected" | "offline";

function newSessionId(): string {
	return crypto.randomUUID();
}

function App() {
	const [messages, setMessages] = useState<ChatMessage[]>([]);
	const [viewerHtml, setViewerHtml] = useState<string>(
		"<p><em>Ask something in chat — this pane shows whatever the agent's last answer produced.</em></p>",
	);
	const [draft, setDraft] = useState("");
	const [sending, setSending] = useState(false);
	const [connectionStatus, setConnectionStatus] = useState<ConnectionStatus>("connected");
	const sessionId = useRef(newSessionId());

	async function sendMessage(message: string) {
		if (!message || sending) return;

		setSending(true);
		setMessages((prev) => [...prev, { role: "user", text: message }]);

		let statusIndex = -1;

		await streamChat(sessionId.current, message, {
			onStatus: (text) => {
				setConnectionStatus("connected");
				setMessages((prev) => {
					if (statusIndex === -1) {
						statusIndex = prev.length;
						return [...prev, { role: "status", text }];
					}
					const next = [...prev];
					next[statusIndex] = { role: "status", text };
					return next;
				});
			},
			onViewer: (markdown) => {
				setConnectionStatus("connected");
				setViewerHtml(marked.parse(markdown, { async: false }) as string);
			},
			onMessage: (text) => {
				setConnectionStatus("connected");
				setMessages((prev) => {
					const next = statusIndex === -1 ? prev : prev.filter((_, i) => i !== statusIndex);
					return [...next, { role: "assistant", text }];
				});
			},
			onError: (text) => {
				setConnectionStatus("offline");
				setMessages((prev) => [...prev, { role: "assistant", text: `⚠️ ${text}` }]);
			},
		});

		setSending(false);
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

		const href = link.getAttribute("href") ?? "";
		const match = href.match(/^app:(topic|lesson):(.+)$/);
		if (!match) return;

		event.preventDefault();
		const [, kind, id] = match;
		void sendMessage(`Show me the ${kind} with id ${id}.`);
	}

	return (
		<div className="app-shell">
			<header className="app-header">
				<span className="app-title">Teaching assistant</span>
				<span className={`connection-status connection-status-${connectionStatus}`}>
					<span className="connection-dot" />
					{connectionStatus === "connected" ? "Connected" : "Offline"}
				</span>
			</header>

			<div className="app-panes">
				<section className="pane pane-chat" aria-label="Chat">
					<div className="chat-log">
						{messages.map((message, index) => {
							if (message.role === "status") {
								return (
									<div key={index} className="chat-status">
										<span className="chat-status-dot" />
										{message.text}
									</div>
								);
							}
							if (message.role === "user") {
								return (
									<div key={index} className="chat-bubble chat-bubble-user">
										{message.text}
									</div>
								);
							}
							return (
								<div key={index} className="chat-assistant-text">
									{message.text}
								</div>
							);
						})}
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

				<section className="pane pane-viewer" aria-label="Viewer" onClick={handleViewerClick}>
					<div dangerouslySetInnerHTML={{ __html: viewerHtml }} />
				</section>
			</div>
		</div>
	);
}

export default App;
