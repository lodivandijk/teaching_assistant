/**
 * Chat + viewer shell — see docs/technical-spec.md §1.
 *
 * The viewer pane has no independent navigation of its own by design: no
 * tabs, no lesson-list/calendar browsing UI. It only ever renders whatever
 * markdown-style document or calendar image the agent's last chat turn
 * produced (via a `list_topics` / `render_topic_detail` /
 * `render_lesson_detail` / `get_week_calendar_image` tool call — see §5).
 * Every request, including routine lookups like "what topics do I have
 * planned", goes through the chat/agent loop — there is no separate
 * no-LLM browsing path. REST is used only to serve the raw bytes of a
 * cached calendar image once the agent has already decided to show one.
 *
 * This is still scaffolding — no real chat or rendering logic yet.
 */
function App() {
	return (
		<div className="app-shell">
			<section className="pane pane-chat" aria-label="Chat">
				<p>Chat pane placeholder — wires up to the agent module's SSE endpoint.</p>
			</section>

			<section className="pane pane-viewer" aria-label="Viewer">
				<p>
					Viewer pane placeholder — renders whatever markdown-style document
					or calendar image the agent's last chat turn produced. No
					independent navigation of its own.
				</p>
			</section>
		</div>
	);
}

export default App;
