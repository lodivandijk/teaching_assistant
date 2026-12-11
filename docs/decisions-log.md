# Decisions Log — Year 4 Teacher Assistant

*Dated entries, one per real decision. Captures the "why," not just the "what" — the spec files hold current-state truth, this holds the reasoning so you're not re-litigating settled questions after a gap.*

---

### 2026-08-01 — Overall project workflow

**Decision:** Concept and spec work happens in a dedicated Cowork project (this one). Once `product-spec.md` is settled, hand off to a single Claude Code session to produce `technical-spec.md` and scaffold the repo. Once the codebase has real, independent module boundaries, use Claude Code's (experimental) agent teams feature to build modules in parallel.

**Rationale:** Agent teammates don't inherit the lead session's conversation history — they only auto-load `CLAUDE.md`, MCP servers, and skills, plus whatever's in their spawn prompt. That means the planning conversation itself never transfers automatically, no matter where it happens. The spec files are what actually carry context across every handoff, so they need to be written as self-contained documents, not references back to "the conversation we had." Parallel agent tooling (agent teams) only pays off once there's independent, non-overlapping work to divide — using it before the architecture is settled would just add coordination overhead with nothing to parallelize.

---

### 2026-08-01 — v1 scope: teacher-only, marking and cross-school review deferred to v2

**Decision:** v1 serves Jen only, with no student-facing features at all. Photo-based marking support and Jen's cross-school (head-of-history) plan review duty are both deferred to v2.

**Rationale:** Marking introduces the largest privacy surface (photos of identifiable student work) and cross-school review is a distinct workflow with its own scope. Deferring both keeps v1 focused on the most acute, immediate pain point — Jen's own planning overhead — without taking on their added complexity up front.

---

### 2026-08-01 — Standing privacy principle: no child personal data ever reaches an LLM prompt

**Decision:** Confirmed jurisdiction is the UK (UK GDPR applies to any student personal data stored; the ICO's Age Appropriate Design Code does not apply, since the app is strictly teacher-facing with no student use in v1). Adopted as a standing design principle, not just a v1 rule: no student-identifying data (names, images, work samples) is ever sent to an AI/LLM API. Differentiation is expressed via abstract tiers (high/medium/low) with need-based descriptors, never tied to a named student in any AI-facing content. This principle is expected to carry into v2's marking feature via anonymisation/pseudonymisation.

**Rationale:** Settling this now avoids having to re-architect later if student data quietly creeps in through a seemingly-innocent feature like differentiation notes. Keeping all AI calls free of child personal data also keeps v1 outside the AADC's scope entirely, rather than needing to argue the point later.

---

### 2026-08-01 — Interaction model: single conversational interface, chat + viewer layout

**Decision:** One chat interface handles brainstorming, structured lesson planning, and timetable/calendar management — there is no separate brainstorming tool or manual scheduling UI; all of it happens through the same conversation (e.g. both "let's plan a rainforest term" and "I have two 1-hour lessons at 9:15 and 10:15..." go through chat). The app layout is two-pane: chat on one side, a rendering/viewer pane on the other that toggles between a browsable lesson list, lesson plan text, the teaching deck, and the calendar. The same viewer pane surfaces the pre-lesson review (1–2 days ahead of a scheduled lesson), scoped to that single lesson.

**Rationale:** Jen's actual planning process is conversational and blends brainstorming, structured output, and scheduling in the same train of thought — separate tools/forms for each would fight how she naturally works through a term's planning rather than support it.

---

### 2026-08-01 — Deployment: self-hosted home server, offline-first, private network access

**Decision:** The app runs on a home server rather than a third-party cloud service, reachable from any of Jen's devices via a private network (Tailscale-style mesh) rather than public internet exposure. The client is offline-first — it caches data locally and syncs with the home server whenever a connection is available. The server requires real backups.

**Rationale:** Keeps Jen's planning data under direct control instead of a vendor's infrastructure, and sidesteps the hardening work a publicly-exposed home service would need. Offline mode matters because a school-network restriction or home-server/internet outage shouldn't stop Jen from planning or checking tomorrow's lesson. Backups matter because the home server becomes the sole authoritative copy of a growing, multi-year body of professional work — client-side caching alone doesn't protect against server hardware failure.

---

### 2026-08-01 — Feature set: curriculum coverage, cross-subject linking, resource library, year-over-year reuse

**Decision:** v1 includes a rolling National Curriculum coverage view (per subject, across the year); cross-subject linking surfaced proactively during planning conversations (e.g. flagging that a geography lesson and a science lesson share a term theme); a reusable asset library (texts, worksheets, links) that builds up as lessons are planned and is expected to be substantially complete by the end of year one; and year-over-year reuse, where a completed year's plan becomes the next year's default starting point instead of a cold start, with revisiting/updating existing plans treated as a first-class action throughout. Differentiation is expressed in three tiers — high / medium / low — replacing the earlier "SEN support + more-able" framing. English lessons additionally ground planning conversations in the actual prescribed text (with a copyright open question — see `product-spec.md` §6/§8 — around how much of a text can reasonably go to an LLM API).

**Rationale:** These emerged from walking through a concrete planning scenario (a rainforest term across geography and science) rather than a feature wishlist — each addresses a specific moment in that walkthrough: content repeating year to year, cross-curricular themes going unnoticed, resources getting lost inside a single conversation, and plans needing revision after a first draft.

---

### 2026-08-01 — Core data concept: topic / learning objective / lesson, and mid-week deviation handling

**Decision:** Adopted a formal concept model: a **topic** (e.g. "rainforests") comprises multiple **learning objectives**, each tagged to a subject; **lessons** are scheduled slots that deliver against one or more objectives (many-to-many — a lesson can cover several objectives, and a topic can span multiple subjects). When a lesson is cancelled, moved, or doesn't finish covering what it planned to, Jen discusses it through the same chat interface and the assistant proposes options grounded in this objective graph — push the outstanding objective to a specific later lesson, split it across two, or free up time by reassigning/cancelling a different lesson — with Jen always making the final call.

**Rationale:** Without a formal topic/objective/lesson model, "curriculum coverage" would just be a vague impression and "handling a cancelled lesson" would be an unstructured conversation with no way to guarantee objectives actually get covered by term end. Modelling it explicitly turns both into the same mechanism: re-satisfying a specific objective against remaining capacity in the term.

---

### 2026-08-01 — Class trips: optional link to learning objectives, detail level deferred

**Decision:** Introduced **trips** as a scheduled event type outside normal lessons (e.g. Kent Life for a Roman reenactment, Canterbury Cathedral for Thomas Becket), planned and discussed through the same chat interface, including brainstorming trip activities. A trip may optionally be linked to a topic's learning objectives and count toward covering them, the same way a lesson does — but this link is not mandatory, since some trips are enrichment without a formal curriculum tie. How detailed the trip record needs to be (logistics, cost, risk assessment, parental consent, beyond just activity planning) is explicitly deferred until v1's core planning features are up and running, rather than decided now.

**Rationale:** Jen is particularly good at organising class trips and would eventually like them fully planned end-to-end, but committing to that scope now — before any of the core planning loop exists — risks over-building a secondary feature before the primary one is proven. Making the objective link optional (rather than required) also avoids forcing every trip into the curriculum-coverage model when not every trip has a formal curriculum purpose.

---

### 2026-08-01 — North star: maximise the teacher's time with students; reporting named as next-phase

**Decision:** Adopted an explicit north star for the whole project, placed at the top of `product-spec.md`: the app exists to help the teacher maximise her time with her students, and every feature (present and future) is judged against whether it actually frees up that time. Also named **reporting** (e.g. parent/school progress reports) as a next-phase direction alongside marking, beyond v1/v2 planning and scheduling — not yet scoped, but expected to inherit the same no-child-data-to-LLM-without-anonymisation constraint already established for marking.

**Rationale:** With the amount of feature surface already generated in this conversation (and more likely to come), there needed to be an explicit filter for future scope decisions rather than relying on each feature seeming individually reasonable. "Does this give Jen more time with students" is that filter. Naming reporting now (even unscoped) keeps the full intended arc — planning/scheduling now, marking and reporting later — visible in the spec rather than only the next step.

---

### 2026-08-01 — Framing: this is an agent with tools and memory, not an app with AI added on

**Decision:** Reframed the system's architecture at the concept level: despite "app" language throughout the spec, it's best understood as an agent with tools (calendar, deck generation, email sending, curriculum tracking, the resource library) and persistent memory (topics, objectives, lessons, events, differentiation content), with a thin chat-plus-viewer interface wrapped around it — not a conventional feature-rich app with a chatbot bolted on. This framing note was added to `product-spec.md` §3 to guide the technical-spec session's architectural approach.

**Rationale:** Nearly every capability discussed (planning, scheduling, differentiation, replanning, event handling) is something the agent *does* on Jen's behalf through conversation, rather than something Jen operates through a conventional UI. Naming this explicitly now avoids the technical-spec session defaulting to a database-and-screens scaffold when what's actually needed is an agent architecture (tools + durable state + an orchestrating conversation loop).

---

### 2026-08-01 — Confirmed handoff point: technical spec happens in Claude Code, not this Cowork project

**Decision:** With v1's concept work complete, confirmed (per the original workflow decision above) that the technical spec conversation happens in a Claude Code session, not here. `product-spec.md`'s status line was updated to reflect it's ready for handoff, with the open questions in §8 expected to be resolved during that session's plan-mode conversation.

**Rationale:** This project's own instructions and README establish spec/concept work here and technical/architecture work in Claude Code, specifically because Claude Code's plan mode is only useful once there's a real product decision to ground it against — which v1's concept now provides.

---

### 2026-08-01 — v1 scope: offline mode and prescribed-text grounding deferred to v2

**Decision:** Confirmed, on review of the completed `technical-spec.md`, that offline mode and prescribed-text grounding — both previously listed as v1 "Yes" features in `product-spec.md` — are deferred to v2. `product-spec.md` updated: both moved into Non-goals, their Goals-section bullets removed, their feature-table rows changed to "No — v2", and the prescribed-text copyright open question (formerly §8) is now scoped to v2 rather than blocking v1. `technical-spec.md` updated to explicitly name prescribed-text grounding as out of scope for v1 alongside its existing offline-mode deferral (§6), so both documents now agree.

**Rationale:** Both had already been discussed and decided against for v1; this review surfaced that `product-spec.md` hadn't been updated to reflect that decision, and `technical-spec.md`'s offline deferral wasn't reconciled against the product spec's feature table. Keeping v1 scoped to the core planning loop (topics/objectives/lessons/timetable/coverage) avoids the added complexity of an offline sync layer and source-text ingestion/copyright handling before the core build is proven. Both remain named intentions for v2.

---

### 2026-08-01 — Post-v1 workflow: feature-by-feature rollout tracked in a new backlog file

**Decision:** Once v1 is up and running, features get added incrementally rather than in a big v2 batch. Created `docs/feature-backlog.md` to hold known deferred features (offline mode, prescribed-text grounding, marking, reporting, cross-school review, fuller event/trip detail, calendar sync) plus a dated intake section for feedback Jen gives once she's actually using the agent day to day. This project (Cowork) remains where that feedback gets discussed and folded into the plan — Jen's real-world usage notes land here first, get triaged into the backlog or directly into `product-spec.md`, and any resulting scope decision still gets a dated `decisions-log.md` entry as usual.

**Rationale:** With v1 building, the natural next flow is "ship the core loop, then layer features on top as Jen's actual usage surfaces what she needs" rather than pre-specifying all of v2 now. A dedicated backlog file keeps that list somewhere durable instead of scattered across conversation turns, and gives Jen's feedback a clear landing spot and a clear path from raw note to scoped decision.

---

### 2026-08-01 — Technical spec finalized and repo scaffolded

**Decision:** `docs/technical-spec.md` written in full (architecture, module boundaries, data model, tech stack, tool surface, deployment, notes for agent teams), and the repo initialized (`git init`) with an initial scaffold: `backend/` (Spring Boot, Gradle, Java 21) with the `core` JPA entities written out in full and `timetable`/`curriculum`/`assets`/`events`/`agent`/`delivery` present as empty packages with `package-info.java` describing each module's scope, and `client/` still to follow. Two implementation choices made during scaffolding, beyond what was settled in the design conversation:

- **Gradle over Maven**, at Jen's preference — build tool has no bearing on any earlier architectural decision.
- **Raw Anthropic Java SDK, not Spring AI**, for the `agent` module. This project is Claude-only, so Spring AI's provider-portability benefit doesn't apply, and the raw SDK avoids abstraction lag on Claude-specific features (adaptive thinking, effort, `BetaToolRunner`) that a cross-provider wrapper is slower to expose.

**Rationale:** The design conversation (data model, architecture, tool surface, module boundaries) was thorough enough to write directly into a self-contained spec without further discussion. Scaffolding the `core` entities immediately, rather than leaving them as prose in the spec, gives Tier 2 teammates a compiling contract to build against rather than a document to reinterpret.

---

### 2026-08-01 — Anthropic API key handled outside version control

**Decision:** Jen's live Anthropic API key was pasted directly into the planning conversation. It was written only to a root-level `.env` file (gitignored from the first commit — `.gitignore` was created before any `git add`), never into `application.yml` or any tracked file, and never echoed back in full afterward. A `.env.example` documents the required variables without real values.

**Rationale:** Standard practice — secrets never enter version control, even a private self-hosted repo. Flagged to Jen that pasting a key into a chat interface should be treated as at least mild exposure regardless of what's done with it afterward; regenerating it in the Anthropic Console is cheap if she wants to be strict about it.

---

### 2026-08-01 — Viewer pane navigation: topic-first Lessons, deck folded into Plan

**Decision:** Reworked the viewer pane from four flat views (Lessons, Plan, Deck, Calendar) down to three (Lessons, Plan, Calendar). Lessons is now topic-first: a collapsible list of topics, each expanding to reveal its lessons; tapping a lesson opens it in Plan. Plan shows the differentiated plan text (tier switcher) with the teaching deck linked inline underneath — no separate Deck view. `product-spec.md` §3's Layout paragraph updated to match. Worked out and confirmed against an interactive mockup before writing it into the spec.

**Rationale:** Jen's mental model is topic → lesson, not a flat lesson list, so the navigation should mirror that instead of making her scan every lesson regardless of topic. The deck only ever gets opened in the context of the plan it belongs to — nobody browses decks independently of their lesson — so a standalone Deck view was an extra tap with no matching use case; folding it into Plan removes that step.

---

### 2026-08-01 — Superseded: dropped tabs entirely in favour of chat-only rendering, calendar as a cached image

**Decision:** Superseded the tabbed viewer (Lessons/Plan/Calendar, above) with a single viewer pane that has no navigation of its own. Jen asks for what she wants in chat and the pane renders whatever the agent's answer produced — a markdown-style document for topics/lessons, or a calendar image for a given week. Items inside a rendered document (topic names, lesson titles) are tappable shortcuts that re-ask the equivalent question, rather than a parallel menu. The calendar itself is now a cached, pre-rendered image (`CalendarWeekRender` in `technical-spec.md` §3) regenerated lazily — marked stale the moment a `Slot` or `Event` changes for that week, actually re-rendered the next time that week's image is requested — rather than an interactive component computed live. `technical-spec.md` §1 updated: dropped the "REST for viewer browsing, chat for the agent" split entirely — routine browsing now goes through the agent like everything else, confirmed explicitly since it reverses that earlier documented split. REST is kept only as a dumb byte-serving path for the calendar image once the agent has already decided to show it. Added `Topic.notes` (§3) as a running freeform discussion log per topic, since a topic's rendered document needed somewhere to hold "other discussion saved against it" beyond the structured fields. `product-spec.md` §3 rewritten to match; the topic-first Lessons/Plan-with-inline-deck navigation entry above is superseded by this one, though the *content* it established (topic-first grouping, deck inline with plan) carries forward into what each rendered document contains.

**Rationale:** Worked through with an interactive mockup before deciding. The tabbed version still had persistent UI chrome and manual navigation state (accordion open/closed, active tab, active tier) that the product's own north star — "an agent with tools and durable memory, not a CRUD app with a chatbot bolted on" — argues against. Chat-only removes that chrome entirely. The retyping cost this would otherwise add is mitigated by making rendered documents tappable. Dropping the REST/chat split was a deliberate, explicitly-confirmed trade: it was originally added for cost/latency reasons that matter at higher request volumes, but for one teacher's daily usage the LLM overhead on a routine lookup is negligible, and a single path is simpler to build and reason about than two. The calendar-as-image approach was chosen because slots change rarely, so paying a render cost on every view is wasted work, and a flat image is trivial to reuse later for the emailed lesson pack.

---

### 2026-08-09 — Build order: calendar renders as HTML for the prototype, PNG caching comes later

**Decision:** The calendar-as-cached-image design (above) is still the v1 target, but the prototype builds a plain `render_week_calendar` HTML tool first — same rendering pipeline as `render_topic_detail`, live from `Slot`/`Event` rows, no `CalendarWeekRender` caching, no staleness tracking, nothing binary to serve. `get_week_calendar_image`/`CalendarWeekRender` and the dumb image-byte-serving REST path both move to "deliberately deferred past the prototype" in `prototype-checklist.md`, along with the open question of *how* to render an image (Java 2D vs. an HTML-to-image pipeline). `technical-spec.md` §1 and §5 updated to describe this as sequencing — build HTML first, add the PNG-cache optimization once that layout is proven — not a change to the eventual design.

**Rationale:** Removes an open technical decision (image rendering technology) and a whole extra REST path from the critical path to a working prototype, with no cost to the eventual architecture — the image version was always meant to be a caching optimization over the same underlying render, so building the HTML version first is strictly a subset of that work, not a detour from it.

---

### 2026-08-09 — Code reconciled with the chat-only rendering spec update

**Decision:** Brought `backend/` and `client/` in line with the architecture change made in the concept-phase conversation (the "Superseded: dropped tabs..." entry above), which had updated the docs but not the code. Added `summary` and `notes` fields to `Topic`; added the `CalendarWeekRender` entity (Postgres `bytea`, unique per academic year + week start, `stale` flag). Rebuilt the client shell (`App.tsx`, `App.css`, `README.md`, the `vite.config.ts` proxy comment) around chat-only rendering — removed the pane-toggle state and tab UI entirely, kept only a responsive stacked layout for narrow screens. Updated the `curriculum`, `timetable`, `events`, and `agent` package-info.java files to reflect the Rendering tool group and the removal of the REST browsing split — `agent`'s previously stated "viewer pane doesn't go through this module" is now the opposite. Also fixed an inconsistency inside `technical-spec.md` itself: §2's module-boundaries description of the `client` package still said it "only depends on the REST contract," left over from before §1 was rewritten — updated to match.

**Rationale:** The docs had been ahead of the code since the previous session, by design (explicitly held off on reconciling until told to proceed). Closing that gap now, before any real Tier 2 implementation starts, so that work is written against the current architecture rather than the superseded one. Both `./gradlew compileJava` and the client's `tsc -b` were run clean after the changes.

---

### 2026-08-09 — Confirmed: draft-then-persist, no staging entity

**Decision:** When Jen is iterating on a topic or lesson conversationally — drafting and revising the rendered markdown-style document, the same way this Cowork session was used to draft Year 4 science content — nothing is written to Postgres until she confirms it. The agent only calls `create_topic`/`update_topic` or `create_lesson`/`update_lesson` at that confirmation point. There is no separate `Draft` entity or staging table in the data model (§3); the in-progress conversation itself holds the unsaved state. Documented explicitly in `technical-spec.md` §5, alongside the Planning tool list.

**Rationale:** This was an implicit consequence of the existing tool-call design (§5's create/update tools are the only write path, and the agent isn't required to call them on every turn) rather than a new mechanism, but it hadn't been stated anywhere, so a future reader (or Claude Code session) could reasonably have assumed a draft table was needed. Confirming it now avoids that ambiguity being rediscovered later. No schema change follows from this — it's a clarification of behaviour, not a new entity.

---

### 2026-08-09 — Prototype built and verified end-to-end against the real API

**Decision:** Built and smoke-tested a working vertical slice per `prototype-checklist.md`'s Phases 0/1/2 and most of Phase 4 (see that file for the item-by-item checklist, now updated to match). Summary of what exists now that didn't before this pass:

- **Repositories** for the `core` entities the prototype touches (`AcademicYear`, `Subject`, `LearningObjective`, `Topic`, `TopicObjective`, `Lesson`, `LessonObjective`, `TimetableTemplate`, `Holiday`, `Slot`).
- **`curriculum` module**: `CurriculumService` — topic/objective/lesson planning, plus the markdown-rendering methods behind `list_topics`/`render_topic_detail`/`render_lesson_detail`.
- **`timetable` module**: `TimetableService` — `set_timetable_template`, `generate_slots_for_year` (materializes `Slot` rows, skipping `Holiday` dates), `add_holiday`, and `render_week_calendar` (a live markdown table from that week's `Slot` rows — the prototype stand-in for the eventual `get_week_calendar_image`/`CalendarWeekRender` caching, per the 2026-08-09 "Build order" entry above).
- **`agent` module**: a real Claude tool-use loop (`AgentChatService`) exposing 18 tools via `AgentToolSchemas`/`ToolDispatcher`, an SSE chat endpoint (`ChatController`), and in-memory conversation history (`ConversationStore`).
- **`client`**: `App.tsx` is a real chat + viewer shell — manual SSE parsing over `fetch` (not `EventSource`, which can't send a POST body), markdown rendering via `marked`, and tappable `app:topic:<id>`/`app:lesson:<id>` links in rendered documents that re-send the equivalent chat message on click (the "tappable shortcut" behaviour from `product-spec.md` §3, now actually implemented, not just described in a comment).

Three implementation choices made along the way, beyond what was already settled in the design conversation or `prototype-checklist.md`:

- **Manual tool-use loop, not `BetaToolRunner`** — a deliberate deviation from `prototype-checklist.md`'s suggestion. The runner instantiates tool classes via reflection/Jackson per call, which doesn't fit tools that need injected Spring-managed services (the domain services wrapping repositories). A hand-written loop gives full control over dispatch into those beans. Verified against the actual Anthropic Java SDK source (`ToolUnion.ofTool`, `MessageCreateParams.Builder.messages()`/`.tools()`, the `_input()`/`ToolUseBlockParam` echo-back pattern) via the SDK repo rather than guessed.
- **Thinking explicitly disabled** for the prototype (`ThinkingConfigDisabled`) — avoids needing to round-trip `ThinkingBlock`s (preserve-unchanged-with-signature) through the manual loop's history. A reasonable simplification to revisit once the loop's correctness was proven; it now has been.
- **Non-streaming Claude calls internally**, even though the client-facing endpoint is SSE — tool-call status events substitute for real token-by-token streaming. `MAX_TOKENS` set to 8192, comfortably under the ~16K non-streaming timeout risk threshold. True streaming is a reasonable next step, not part of this pass.

**One tool-surface gap found by testing, fixed on the spot:** `generate_slots_for_year`/`add_holiday` require an explicit `academicYearId`, but there was no way to discover an already-existing year's id (unlike `create_subject`/`create_topic`, which default to "the current year" on their own). The model handled the missing capability gracefully — it recognized the gap, avoided guessing or creating throwaway data, and asked for clarification — but the gap was real. Added `get_current_academic_year` and a system-prompt note to check it first.

**Verification:** two full multi-turn conversations against the real Anthropic API and a local Postgres (role/database created for local dev, documented in the new `backend/README.md`) — (1) academic year → subject → topic → objective → linked → rendered, and a same-session follow-up generating a full three-tier-differentiated lesson, confirming conversation continuity; (2) timetable setup → ~700 slots generated for the year → a specific week's calendar rendered correctly as a markdown table. Both `./gradlew compileJava` and the client's `tsc -b` pass clean throughout.

**Remaining, explicitly not done this pass** (per `prototype-checklist.md`'s now-updated Phase 0/3/4): a real migration tool (Flyway — still `ddl-auto: update`); `client/Dockerfile` and wiring it into `docker-compose.yml`; automated test coverage (verification so far is the manual smoke tests above, not a test suite).

**Rationale:** `prototype-checklist.md` turned out to define "prototype" more broadly than assumed at the start of this pass (it explicitly wants timetable setup and a calendar render, not just the topic/lesson planning loop) — discovered partway through by checking `git status` against unfamiliar files, not assumed from memory. Closing those gaps rather than stopping at the narrower scope keeps this session's output matching the checklist that was actually written to guide it, and the `get_current_academic_year` gap is exactly the kind of thing a real smoke test against the live API surfaces that reasoning about the tool list in the abstract wouldn't have caught.

---

### 2026-08-09 — Added Anthropic's web search tool to the agent, capped at 5 searches/turn

**Decision:** Added `web_search` (`web_search_20250305`) to the agent's tool surface, per `technical-spec.md` §5's new "Research" group. Prompted by Lodi wanting the app itself able to look things up (starting with National Curriculum content for `CurriculumStatement`), after clarifying that no networking/Tailscale change was needed — this is an Anthropic-hosted server tool, executed on Anthropic's infrastructure, not something requiring the container to reach arbitrary websites. `max_uses` capped at 5 per turn. `technical-spec.md` §4 also corrected in passing: its "Claude integration" row still said `BetaToolRunner`, which was already stale against the actual manual tool-use loop built and logged on 2026-08-09 above — fixed to match.

**Rationale:** 5 searches/turn keeps a single conversational turn's cost bounded (billed per search, $10/1,000, on top of token cost) without being so tight it can't complete a multi-source lookup like compiling several National Curriculum statements in one go — consistent with the cost-conscious framing already applied to the Sonnet 5 default. Flagged, not yet solved: the manual tool loop's `ConversationStore` must round-trip `encrypted_content`/`encrypted_index` on `server_tool_use`/`web_search_tool_result` blocks unchanged for multi-turn conversations to keep working, the same class of constraint already handled for `ThinkingBlock`s — worth explicit test coverage when this is actually implemented, not just assumed to work.

---

### 2026-08-09 — Calendar visual style: colour-coded by subject category

**Decision:** Confirmed the standard visual base for the weekly calendar render: times down the left, days (Mon–Fri) across the top, matching Jen's actual timetable — and each cell colour-coded by category (core subjects, Topic, specials, routine/admin), with a small legend, rather than a plain uncoloured grid. Chosen from two mockups worked through in this Cowork project (a minimal uncoloured grid vs. the colour-coded version) — the colour-coded one ("Style B") was picked. `product-spec.md` §3 and `technical-spec.md` §5 (`render_week_calendar`) both updated to describe this as the standard look, carried through unchanged from the prototype's live HTML render into the eventual cached-image version (`get_week_calendar_image`).

**Rationale:** A plain grid makes the shape of a day (how much is core teaching vs. routine vs. topic vs. specials) hard to read at a glance; colour-coding by category makes that scannable without adding any new interaction — still a flat, non-interactive render, just a better default look for it.

---

### 2026-08-09 — Chat + viewer shell visual style confirmed

**Decision:** Confirmed a polished visual style for the app shell, replacing the current bare/unstyled prototype layout, worked through as mockups in this Cowork project. Header bar with app name and a connection-status indicator, background a light purple/mauve tint (deeper purple fill in dark mode). Chat pane: Jen's messages as right-aligned bubbles, assistant replies as plain left-aligned flowing text in the serif "voice" font (no bubble), status line as a small muted italic line with a static dot, input as a rounded pill with a circular accent-filled send button. Viewer pane: rendered documents get an eyebrow label, bold title, muted summary, objective rows with colour-coded subject tag chips (reusing the calendar's subject colour categories, previous entry) and status pills, and lessons as a tappable list with a trailing chevron rather than plain underlined links. Written up in `product-spec.md` §3. No change to interaction model, tool surface, or data model.

**Rationale:** The prototype's shell was functional but visually bare; the mockups gave Lodi something concrete to react to before handing this to a Claude Code session to actually implement in `client/src/App.css`/`App.tsx` (out of scope for this Cowork project per its own instructions — concept/spec only). Reusing the calendar's subject colour categories for the objective tag chips keeps colour meaning consistent across the app rather than introducing a second unrelated colour scheme.

---

### 2026-08-09 — Send button icon: hand-drawn yellow sunflower, not a standard icon

**Decision:** The circular send button on the chat input pill (previous entry) uses a small hand-drawn sunflower icon — eight yellow petals around a dark amber centre — instead of a standard arrow glyph. Confirmed after two mockup passes (first tried the closest standard icon-set match, a generic flower outline, then a custom drawn sunflower once that wasn't close enough). `product-spec.md` §3 updated to describe it and to note it needs a small inline custom SVG in the client rather than an icon-font reference, since no standard icon set used by the app has a dedicated sunflower glyph.

**Rationale:** A one-off personal/aesthetic touch Lodi asked for directly; noting the icon-font limitation in the spec now avoids Claude Code spending time hunting for a "sunflower" icon that doesn't exist in the standard set before landing on the same custom-SVG conclusion.

---

### 2026-08-09 — `render_week_calendar` rebuilt as a colour-coded HTML grid

**Decision:** Reconciled `TimetableService.renderWeekCalendarMarkdown` against the two spec updates above, made in the other session after the prototype's first pass (which had shipped a flat chronological list — date/time/subject/status, one row per slot — not the grid the spec described). Now: one row per distinct time band across the week's `Slot`s, one column per weekday (Mon–Fri), each cell background-coloured by category (`SlotType` mapped to Core/Topic/Specials/Routine via a fixed `Map`) with a legend below the table. Raw HTML, not a markdown table — GFM tables can't carry per-cell styling, and `marked` (client-side) passes raw HTML through untouched. Verified against real generated `Slot` data via the chat endpoint: correct grid shape, correct category colours, legend renders.

**Rationale:** The method name (`...Markdown`) is now a slight misnomer — it emits an HTML fragment, not pure markdown — but left unchanged rather than renamed, since callers (the tool dispatcher) only care about the string it returns, and renaming purely for label accuracy isn't worth the churn right now.

---

### 2026-08-09 — Chat + viewer visual style implemented

**Decision:** Implemented the three visual-style spec updates above (shell, sunflower icon, calendar colours already done) across both client and server:

- **New shared `SubjectCategory` enum** (`core`) — the single source of truth for the four category colours, with `fromSlotType` (used by `TimetableService`'s calendar) and `fromSubjectName` (new, used by objective chips — Subjects are Jen's free-text names, not constrained to `SlotType`'s enum, so this matches known names and falls back to the Topic colour for anything else, e.g. Geography/History). `TimetableService` refactored to use it instead of its own private copy, so the calendar and the chips can't silently drift apart.
- **`CurriculumService`'s three rendering methods rebuilt**: `list_topics`/topic-detail's lesson list/render_topic_detail's objectives now emit the eyebrow/title/meta/summary/objective-row/tap-list/chevron structure the spec describes, as raw HTML with CSS classes (chip/pill colours inline, same pattern as the calendar). Free-text content Claude actually wrote (`planContent`, `deckContent`, topic notes) stays plain markdown, deliberately *not* wrapped in a raw HTML tag — CommonMark stops parsing markdown syntax inside an HTML block, so wrapping would have silently broken formatting (headers, bold, lists) inside lesson plans. Status pill colours: delivered = green, pending = amber (as specified), partially_delivered = teal and skipped = grey (not specified, chosen to extend the scheme consistently).
- **Client**: `App.tsx` restructured with a header bar (app name + a `connected`/`offline` indicator, tracked from `onError` vs. any successful stream event — an approximation, since the transport is a request-per-message SSE stream, not a persistent socket to genuinely monitor), chat bubbles for Jen's messages vs. plain serif-font flowing text for the assistant's (no bubble), a static-dot status line, and a rounded-pill input with a circular send button. New `SunflowerIcon.tsx` — inline SVG, eight petals via one `<ellipse>` rotated in a loop, since no icon set has this glyph. `App.css` gained CSS custom properties for the purple header/accent (light + a deeper-purple dark-mode override) and the new structural classes the server's HTML now targets.

Verified against real data via the chat endpoint: topic detail renders with correct chip/pill markup and colours, markdown sections (`## Objectives`, `## Lessons`) still parse correctly despite the surrounding raw HTML. Both `./gradlew compileJava` and the client's `tsc -b` pass clean.

**Rationale:** Splitting the colour categories into one shared enum (rather than duplicating the mapping in both `timetable` and `curriculum`) was a small extra step beyond what the spec asked for, but avoids the two features' colour schemes drifting apart the first time one of them changes independently — worth the minor coupling between the two modules for a value used purely for display consistency.

---

### 2026-12-10 — Next phase scope after reviewing the prototype

**Decision:** After walking through the prototype with Lodi, agreed the next phase (written up as Phases A–D in `prototype-checklist.md`):

- **Everything stays in this app**, rather than Jen working in ChatGPT/Claude.ai or connecting Claude.ai to the app's data. The app gains what she uses those tools for: web search, PowerPoint decks, and saved chats.
- **Direct Anthropic Java SDK stays; Spring AI later.** Richer context comes from code we write either way: a per-request snapshot (date, year, active topics, this week), saved history with old viewer pages shortened, and the existing tools. Spring AI is revisited when the asset library needs document search.
- **Past chats in a sidebar**, like ChatGPT/Claude.ai, not one running conversation. Conversations are stored in Postgres.
- **Calendar cells show subject and lesson title** once a lesson is scheduled (e.g. "Science: Habitats L2").
- **Slot types are data Jen can change**, not a fixed enum in code, so a new subject (Music, History) needs no developer change.
- **Decks are built by the server from a master `.pptx` template** stored by the app, which can be replaced at any time; every deck uses the current master.
- **One container:** Spring Boot serves the built client. No separate client container.
- **Flyway before any new tables.**
- **Email delivery moves to Phase 2**, including the choice of sending service. **Functional testing approach is still to be discussed.**

**Rationale:** What the app has that general chat tools don't is a lasting, structured record of Jen's year (timetable, objectives, delivery), which coverage and replanning depend on. Closing the gap on chat experience (search, decks, history, streaming, thinking) is cheaper than giving that up. Editable slot types and a replaceable deck master both keep routine school changes in Jen's hands instead of needing a code change.

---

### 2026-12-10 — Phase A: Flyway baseline, one container, nightly backups

**Decision:** Flyway now owns the schema. `V1__baseline.sql` reproduces exactly what `ddl-auto` had been creating from the `core` entities, and `ddl-auto` is now `validate`. `baseline-on-migrate` marks an existing `ddl-auto` database as V1 instead of failing, so the home server's data carries over untouched. The client is built inside the backend image (multi-stage Dockerfile, build context moved to the repo root) and served by Spring Boot, so there's still a single `app` container. Backups run as a third compose service on the stock `postgres:16-alpine` image: `pg_dump` at 02:00 Europe/London into `./backups`, 14 days kept.

**Rationale:** Baseline-on-migrate avoids a manual migration step on the server. Reusing the Postgres image for backups needs no new image or host cron, and keeps `pg_dump` the same version as the server. The off-box copy is left open, since its destination (external drive vs. cloud) is still undecided per `technical-spec.md` §6.

---

### 2026-12-10 — Phase B: saved chats, streaming, thinking, web search

**Decision:** Conversations are stored in Postgres (`V2__conversations.sql`): one row per chat, and one JSONB row per Anthropic `MessageParam`, stored exactly as the SDK serialises it so thinking signatures and encrypted web search results replay unchanged. The client keeps the open chat's id in local storage, so a reload reopens it. Replies stream token by token (SSE events carry JSON, because SSE strips leading spaces from plain data). Adaptive thinking is on, `max_tokens` is 32k, and a reply that hits the limit runs none of its tool calls, so a half-written lesson plan is never saved. The system prompt is prompt-cached; a short per-request snapshot (date, year, active topics, this week's lessons) follows it uncached. Viewer pages from earlier turns are replaced with a one-line note before sending, but kept in full in storage so reopened chats show them. Web search is capped at 5 per turn. Default model is now Sonnet 5.5; chat titles come from Haiku 5.5.

**Rationale:** Storing the SDK's own JSON avoids a second message model to keep in step with the API. Shortening old viewer pages keeps long chats cheap without losing anything Jen can see. On a turn that fails partway, the completed steps are saved with a closing note, because tools may already have changed her data.

---

### 2026-12-10 — Phase C: editable slot types and a working calendar

**Decision:** The `SlotType` enum is now a `slot_type` table (V3 migration converts existing data), with tools to list, add, rename and recategorise types; each type's category sets its calendar and chip colour. Lessons go on the calendar with `schedule_lesson` and show as "Subject: title". The week grid uses every start and end time as row boundaries, so a long period spans rows, and holidays show by name. Slot generation is safe to repeat and takes a `fromDate` for mid-year timetable changes; adding a holiday removes its slots and unschedules their lessons. `cancel_slot`, `reschedule_lesson`, `unschedule_lesson`, `query_available_slots`, `get_remaining_capacity` and `unlink_lesson_objective` are built. Each tool call runs in one transaction.

**Rationale:** Routine slots (category ROUTINE) can't hold lessons, which keeps the old "no planning for Break" rule now that types are data. Cancelling or removing a slot unschedules its lesson instead of deleting it, so Jen can replan its objectives. A phone layout was added as Phase E, done after decks so it covers every screen.

---

### 2026-12-11 — Phase D: lesson decks from a replaceable master

**Decision:** Claude writes slide content (titles, short on-slide lines, speaker notes) through a `create_lesson_deck` tool; the server builds the `.pptx` with Apache POI from the current master, filling its "Title" and "Title and Content" layouts, and stores it per lesson (`lesson_deck`, V4 migration). The master lives in the database (`deck_template`, newest wins) and Jen replaces it from the sidebar; with none uploaded, a plain built-in 16:9 master is used. A Markdown outline of the slides is kept in `Lesson.deckContent` and shown under the plan with a download button. Existing decks aren't rebuilt automatically when the master changes; Claude rebuilds on request.

**Rationale:** Filling the master's own layouts means fonts, colours, backgrounds and logos come from the school's file with no styling code here. Storing masters and decks in Postgres keeps them in the nightly backup. Not rebuilding automatically avoids silently changing slides Jen may already have edited and downloaded.

---

### 2026-12-11 — Phase E: phone layout

**Decision:** Below 700px wide, the chat fills the screen and the viewer becomes a full-screen sheet that slides up whenever the assistant shows something, with "Done" to close it and "View" in the header to reopen it. The calendar keeps a readable width and scrolls sideways rather than squeezing five days into a phone. iPad and desktop are unchanged. Same web app and PWA, no separate native app.

**Rationale:** A sheet keeps the "chat plus one viewer, no navigation of its own" model from the product spec on a screen too narrow for two panes. Sideways scrolling keeps the timetable legible; a squeezed grid wraps every subject name letter by letter.

---

### 2026-12-11 — Assistant replies use the app's normal font

**Decision:** The assistant's replies in the chat now use the same sans-serif font as the rest of the app, instead of the serif "voice" font chosen on 2026-08-09. They're still plain text with no bubble.

**Rationale:** Lodi asked for it after trying the app. The serif font made replies look out of place next to everything else.

---

### 2026-12-11 — Web fetch: Claude can read a page Jen links to

**Decision:** Added Anthropic's `web_fetch` server tool (`web_fetch_20250910`) beside web search: up to 5 pages per message, each capped at 20k tokens. Claude reads a link Jen pastes, and can open a search result to check it before recommending it. When a saved chat is loaded again, each fetched page is replaced by a one-line note giving its address, and that message's thinking blocks are dropped.

**Rationale:** Anthropic Java SDK 2.34 reads a saved fetch result back as the wrong type, and the API then rejects the next message in that chat. Removing the page fixes that, and it also stops whole pages being resent with every later message. The note matters: without it, Claude can't see that it read the page and wrongly decides it made the content up. The API won't accept edited thinking, so a message we change has to lose its thinking.

---

### 2026-12-11 — Deploy to the greenhouse Raspberry Pi with a script from the Mac

**Decision:** The app runs on the Raspberry Pi that already hosts the greenhouse app, under Docker Compose in `/opt/teaching-assistant`, on port 8081 (greenhouse has 8080; the host port is now the `APP_PORT` setting). `scripts/deploy.sh`, run by hand from the Mac over Tailscale, copies the committed code to the Pi, builds the image there and restarts the app, keeping the image that was running as `teaching-assistant-app:previous` for a one-step rollback. No CI/CD pipeline, self-hosted runner or image registry for now.

**Rationale:** It matches how greenhouse is deployed (manual, from a clean commit, over Tailscale), so there is one way of working for both apps and nothing on the Pi listens to GitHub. Building on the Pi is slow but needs no registry or cross-platform build. An automated pipeline can be added later on top of the same Compose setup if manual deploys become a chore.

**Update, same day:** The Pi doesn't have enough disk space for this, so for now the app runs on Lodi's Mac with plain `docker compose up -d --build` from a separate clone, reached at the Mac's Tailscale IP on port 8080. The Pi script and setup stay in the repo for when the Pi has room or the Mac mini server arrives.

---

### 2026-12-11 — Sunday parent update, shared to WhatsApp by Jen

**Decision:** Every Sunday at 7pm (UK time), the app drafts the coming week's update for the class parents' WhatsApp group as a new chat, then sends a notification to any device where Jen turned reminders on. The update covers PE days, trips and events, INSET days and holidays, and topics starting that week. A week with no school days gets no update. Jen can switch the whole job off from the sidebar; it's on by default. Any message for parents shows as a card with **Share to WhatsApp** (a `wa.me` link that opens WhatsApp with the text filled in) and **Copy**, and Jen picks the group and sends it herself. Events (trips, non-uniform days, concerts) are now saved through the chat on the existing `event` table and appear on the week calendar. Notifications use Web Push with a signing key the app generates itself (V6 migration).

**Rationale:** Lodi confirmed the school allows WhatsApp for parent messages. Automatic posting to a group would need unofficial WhatsApp automation, which risks getting her number banned, and Jen should read anything before parents see it. Drafting from the calendar alone keeps children's data out of the prompt. Web Push works from the home-screen app on iPhone and iPad (iOS 16.4+), but only over an https address. Over plain http the update still appears in her chats, just without a notification.

**Also:** the "where things stand" note sent to Claude is now built once per message, not again after each tool call. Rebuilding it showed Claude its own new saves as if they were already there, so it told Jen an event "was already on the calendar".


---

### 2026-12-11 — Softer, more modern week calendar

**Decision:** The week calendar is now rounded tiles with small gaps between them instead of a grid of grey lines. Day headers show the weekday small and the date large, and today's column is highlighted in the app's purple. Times sit quietly down the side, routine slots (registration, break, lunch) are faded, and events are amber tiles. Tile colours still come from the server's subject categories. All other styling moved from inline styles to the client's `.cal` classes.

**Rationale:** Lodi asked for a calendar that looks more modern with softer edges. Faded routine slots make the lessons stand out, which is what Jen scans for. Keeping layout in CSS means later look changes need no server change.

---

### 2026-12-11 — Adjustable divider between chat and viewer

**Decision:** On iPad and desktop, Jen can drag the bar between the chat and the viewer to give either side more room, from 25% to 75% of the width. Each device remembers its own setting, double-clicking the bar puts it back in the middle, and the arrow keys move it too. When the viewer is narrow, the calendar scrolls sideways instead of squeezing. Phones keep the full-screen viewer sheet and have no bar.

**Rationale:** Lodi asked for it. Planning a lesson needs a wide chat, and checking the week needs a wide calendar. The 25% and 75% limits stop either side from disappearing.

---

### 2026-12-11 — Softer, more modern lesson page

**Decision:** The lesson page starts with the title and small chips for the subject, when the lesson is scheduled, and its topic (tap to open). Each numbered section of the plan sits in its own rounded card with the number in a purple badge, and key vocabulary shows as word chips. The slides get their own card with the download button and the slide outline. Claude still writes the plan as plain Markdown in the same eight-part structure; the server wraps each "## n. Heading" section in a card when it draws the page.

**Rationale:** Lodi asked for the lesson plan to look softer and more modern, to match the calendar. Doing it when the page is drawn means every saved plan gets the new look, and Claude's instructions don't change.

---

### 2026-12-11 — Updates show up without reloading twice

**Decision:** The server now tells browsers to always check for a new copy of the page and the service worker (`Cache-Control: no-cache`). Built files under `/assets/` are kept forever, because their names change with each build. The app looks for a new version whenever it's opened or brought back to the front, and hourly while it stays open. When it finds one, it reloads itself.

**Rationale:** Lodi saw the orb copy keep showing an old version. With no caching instructions, browsers guessed how long to keep the page, and the home-screen app only noticed an update on the second load. Jen would have hit the same thing after every deploy.

---

### 2026-12-11 — Voice: speak a message, and hear replies read aloud

**Decision:** A microphone button next to the message box lets Jen speak instead of type. Her words fill the box as she talks, and she checks them before sending. Every reply has a "Read aloud" button that reads it in a British voice; tapping it again stops it, and starting another reply stops the first. Both use the device's built-in speech recognition and voices (`SpeechRecognition` and `speechSynthesis`, set to en-GB), so there is no new service or cost. Read-aloud leaves out emoji and WhatsApp's asterisks. The microphone only appears on a secure (https) address where the browser supports it; elsewhere the keyboard's own microphone key still works. Hands-free back-and-forth conversation is not built yet.

**Rationale:** Lodi chose these two to start. Built-in speech keeps everything on the device and needs no new account. Spoken words become text exactly like typed ones, so the rule about no children's data is unchanged. Speaking a name by accident is easier than typing one, but the text appears for her to check before it's sent.

---

### 2026-12-11 — Term view, and topics record which slots they're taught in

**Decision:** A new half-term page shows weeks down the side and one column per recurring lesson slot of the topics running then (for example Mon 13:50 Science, Tue and Fri 13:50 Topic). Each tile is written, outline only, free, cancelled or an INSET day, and objectives no lesson covers yet are listed underneath. A half term runs between holidays of two or more school days, so single INSET days show inside it. Topics now record which slot types they're taught in (`topic_slot_type`, V7 migration); the assistant asks when a topic is created. Jen asks "show me this half term" and the assistant calls `render_term_view`.

**Rationale:** Lodi chose to ask when the topic is created over guessing from lessons or showing every slot. It gives the term view something to show before any lesson exists, and lets the coming topic outline place lessons only in the right slots. The outline (step 2 of the plan) builds on this next.

---

### 2026-12-11 — Term view: one-line title, grouped headings, subject filter

**Decision:** The term view's title reads "Half term 4 Jan – 12 February 2027" on one line at one size. Column headings show each weekday once across its columns, then the subject with its start time underneath, without wrapping; a wide grid scrolls sideways with the week labels pinned on the left. Jen can ask for one subject ("just the Maths slots"), which shows only those slots and only the topics taught in them.

**Rationale:** Lodi found the three-part headings wrapped badly in the full view, and that asking for Maths alone still showed every slot.
