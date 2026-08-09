import { useRef, useState } from "react";
import { marked } from "marked";
import { streamChat } from "./chatStream";

/**
 * Chat + viewer shell — see docs/technical-spec.md §1.
 *
 * The viewer pane has no independent navigation of its own by design: no
 * tabs, no lesson-list/calendar browsing UI. It only ever renders whatever
 * markdown-style document the agent's last chat turn produced (via a
 * `list_topics` / `render_topic_detail` / `render_lesson_detail` /
 * `render_week_calendar` tool call — see §5). Every request, including
 * routine lookups like "what topics do I have planned", goes through the
 * chat/agent loop.
 *
 * Rendered documents link topic/lesson titles as `app:topic:<id>` /
 * `app:lesson:<id>` — clicking one re-asks the equivalent question in chat
 * rather than being a parallel navigation UI (see product-spec.md §3's
 * "tappable shortcuts" note).
 *
 * Prototype note: markdown is rendered via `dangerouslySetInnerHTML`
 * without sanitization. Fine for now — the content only ever comes from
 * our own model's tool output, driven by Jen's own conversation — but
 * should get a sanitizer (e.g. DOMPurify) before this is exposed any more
 * broadly than a single trusted user on a private network.
 */

interface ChatMessage {
	role: "user" | "assistant" | "status";
	text: string;
}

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
	const sessionId = useRef(newSessionId());

	async function sendMessage(message: string) {
		if (!message || sending) return;

		setSending(true);
		setMessages((prev) => [...prev, { role: "user", text: message }]);

		let statusIndex = -1;

		await streamChat(sessionId.current, message, {
			onStatus: (text) => {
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
				setViewerHtml(marked.parse(markdown, { async: false }) as string);
			},
			onMessage: (text) => {
				setMessages((prev) => {
					const next = statusIndex === -1 ? prev : prev.filter((_, i) => i !== statusIndex);
					return [...next, { role: "assistant", text }];
				});
			},
			onError: (text) => {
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
			<section className="pane pane-chat" aria-label="Chat">
				<div className="chat-log">
					{messages.map((message, index) => (
						<div key={index} className={`chat-message chat-message-${message.role}`}>
							{message.text}
						</div>
					))}
				</div>
				<form className="chat-input" onSubmit={handleSend}>
					<input
						type="text"
						value={draft}
						onChange={(event) => setDraft(event.target.value)}
						placeholder="Let's plan a rainforest topic for term 3..."
						disabled={sending}
					/>
					<button type="submit" disabled={sending || !draft.trim()}>
						Send
					</button>
				</form>
			</section>

			<section className="pane pane-viewer" aria-label="Viewer" onClick={handleViewerClick}>
				<div dangerouslySetInnerHTML={{ __html: viewerHtml }} />
			</section>
		</div>
	);
}

export default App;
