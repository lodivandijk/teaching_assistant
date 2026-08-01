import { useState } from "react";

/**
 * Placeholder chat + viewer shell — see docs/technical-spec.md §1/§6.
 *
 * Layout: side-by-side on wide screens (iPad landscape, Windows laptop),
 * a tab toggle between Chat and Viewer on narrow screens (iPhone, iPad
 * portrait). No real chat or viewer logic yet — this is scaffolding to
 * build the actual panes into, not a working feature.
 */

type Pane = "chat" | "viewer";

function App() {
	const [activePane, setActivePane] = useState<Pane>("chat");

	return (
		<div className="app-shell">
			<nav className="pane-toggle" aria-label="Switch pane">
				<button
					type="button"
					aria-pressed={activePane === "chat"}
					onClick={() => setActivePane("chat")}
				>
					Chat
				</button>
				<button
					type="button"
					aria-pressed={activePane === "viewer"}
					onClick={() => setActivePane("viewer")}
				>
					Viewer
				</button>
			</nav>

			<main className="panes">
				<section
					className="pane pane-chat"
					data-active={activePane === "chat"}
					aria-label="Chat"
				>
					<p>Chat pane placeholder — wires up to the agent module's SSE endpoint.</p>
				</section>

				<section
					className="pane pane-viewer"
					data-active={activePane === "viewer"}
					aria-label="Viewer"
				>
					<p>
						Viewer pane placeholder — toggles between lesson list, lesson
						detail, calendar, and pre-lesson review, driven by plain REST
						endpoints (no LLM round-trip).
					</p>
				</section>
			</main>
		</div>
	);
}

export default App;
