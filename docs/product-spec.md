# Product Spec — Year 4 Teacher Assistant

*Status: v1 concept complete — ready to hand off to a Claude Code session for the technical spec. The open questions in §8 are expected to be resolved during that session's plan-mode conversation, not before. Written during the concept-phase conversation in this Cowork project. Should read as self-contained — the eventual reader (a Claude Code session) will not have seen the conversation that produced it.*

## North star

**The absolute key concept: this app exists to help the teacher maximise her time with her students.** Planning, differentiation, scheduling, and — eventually — marking and reporting are all forms of overhead that pull a teacher's time away from actually teaching. The app's job is to absorb as much of that overhead as it credibly can. This is the test for every feature, present and future, not just the ones already agreed: does it give Jen more time with her students, or is it just interesting to build? If a proposed feature can't answer that clearly, question whether it belongs — especially since this runs self-hosted on infrastructure that has to be maintained, so added scope is also added ongoing upkeep, not just a one-time build cost.

Planning and scheduling (this document's v1) come first because they're the most acute, immediate overhead. Marking and reporting are named now as the next-phase direction beyond v1/v2 — not yet scoped, but part of the same underlying mission, and expected to follow the same core constraint already established for marking: no child-identifying data reaches an LLM without anonymisation.

## 1. Problem & users

- **Primary user (v1): the teacher only.** One named user, Jen — a Year 4 teacher at a UK primary school who is also head of history for the school. No student-facing features and no student use of the app in v1.
- **Pain point:** heavy manual overhead across lesson planning, differentiation, and tracking/organisation, spread across multiple subjects, repeated substantially from scratch each year. Jen also has a cross-school responsibility (reviewing history plans as head of history) that currently has no dedicated tool. She also lacks a low-friction place to capture and develop ideas before they become structured plans.
- **Good outcome:** a single conversational place to move from theme/idea level down to subject-by-subject, lesson-by-lesson plans and teaching decks, with an easily-amendable calendar, differentiation built in across three tiers, and — from year two onward — a head start from the previous year's plans and reusable assets instead of a cold start. Used primarily on iPad/iPhone.

## 2. Goals

- Reduce the manual overhead of planning and organising across subjects.
- Support differentiation (high / medium / low) without extra manual rework, via tailored versions of lesson content.
- Give Jen a single conversational space that covers brainstorming, structured lesson planning, and timetable/calendar management — not separate tools for each.
- Surface curriculum coverage and cross-subject connections (e.g. a theme spanning geography and science in the same term) as planning happens, not as an afterthought.
- When a lesson is cancelled, moved, or simply doesn't cover everything it planned to, help Jen re-satisfy the affected learning objectives elsewhere (another lesson, reclaimed time from a different subject) through discussion, rather than just leaving a silent gap.
- After the first full year, give Jen a head start on the next: assume the previous year's plan as the starting point, with a reusable library of assets, and let her revise from there rather than starting cold.
- Get finished plans/decks from the app onto her school laptop / into the school's systems, on demand, via email to her work account.

## Non-goals (explicitly out of scope for v1)

- **Marking support** (e.g. photo of student work → AI-assisted feedback). Deferred to v2. When built, will use anonymised/pseudonymised student references, not names.
- **Reporting** (e.g. parent/school progress reports). Not yet scoped — named now, alongside marking, as the next-phase direction beyond planning/scheduling (see North star above), to be defined once marking is underway.
- **Cross-school plan review** (Jen's head-of-history duty of reviewing other teachers' plans). Deferred to v2.
- **Prescribed-text grounding** (planning English lessons against the actual source text rather than discussing it generically). Deferred to v2 — the copyright question in §5/§8 (how much of a text can reasonably go to an LLM API) needs a real answer before this ships, and that hadn't been resolved when the technical spec was written.
- **Offline mode** (client-side caching so the app stays usable, read-cached, when the home server or network is unavailable). Deferred to v2 — the technical spec builds the core read/write API surface first and adds an offline layer once that's settled, rather than designing it in from day one.
- Any student-facing use of the app — this is a teacher tool only, in v1 and for the foreseeable future.
- Building for the Windows laptop as a primary platform — it's a delivery target (via email) only, not a design target.

## 3. Interaction model

**What kind of system this is:** despite the "app" language used throughout this document, this is best understood as an agent with tools and persistent memory, not a conventional feature-rich app with AI added on top. The intelligence and the actions — writing lesson plans, generating decks, updating the calendar, tracking curriculum coverage, proposing replans — live in the agent. The interface described below (chat + viewer pane) is a relatively thin window onto that agent's tools (calendar, deck generation, email sending, curriculum tracking, the resource library) and its persistent state (topics, objectives, lessons, events, differentiation content), not a traditional CRUD application with a chatbot bolted on. The technical spec should be approached accordingly — as an agent architecture (tools + durable memory + an orchestrating conversation loop), with the UI built around it.

The app is built around one conversational interface that handles brainstorming, structured lesson planning, timetable/calendar management, *and* trip planning — these are not separate tools. Examples of what the same chat handles:

- **Term/topic planning:** "My class are studying rainforests for term 3, focused on South America. 6 lessons assigned to geography, 6 to science." → a conversation develops themes, learning objectives, National Curriculum alignment, current pedagogy, and differentiation across three tiers (high / medium / low), producing lesson plans and teaching decks.
- **Timetable/calendar setup:** "This year I have two 1-hour lessons at 9:15 and 10:15, then break until 11:45..." → the same chat updates the calendar directly, rather than requiring a separate scheduling UI.
- **Revisiting/updating existing plans:** reopening and amending a previously generated plan is a first-class, expected action, not an edge case.

**Reference: Jen's current weekly timetable** (confirmed 2026-08-01, for grounding the timetable/calendar module — the morning is identical Monday–Friday; afternoons vary by day):

| Time | Monday | Tuesday | Wednesday | Thursday | Friday |
|---|---|---|---|---|---|
| 8:40–9:00 | Registration | Registration | Registration | Registration | Registration |
| 9:00–10:00 | Maths | Maths | Maths | Maths | Maths |
| 10:00–10:25 | Worship (Assembly) | Worship (Assembly) | Worship (Assembly) | Worship (Assembly) | Worship (Assembly) |
| 10:25–11:00 | Whole Class Reading | Whole Class Reading | Whole Class Reading | Whole Class Reading | Whole Class Reading |
| 11:00–11:15 | Spelling | Spelling | Spelling | Spelling | Spelling |
| 11:15–11:30 | Break | Break | Break | Break | Break |
| 11:30–12:30 | English | English | English | English | English |
| 12:30–1:30 | Lunchtime | Lunchtime | Lunchtime | Lunchtime | Lunchtime |
| 1:30–1:50 | Accelerated Reader | Accelerated Reader | Accelerated Reader | Accelerated Reader | Accelerated Reader |
| 1:50–2:30 | Science | Topic | French | PE | Topic |
| 2:30–3:00 | *(Science continues)* | PE | RE | Computing | Art |

Note Tuesday and Friday afternoons are "Topic" slots — the subject-agnostic lesson type that delivers against whichever topic Jen is running (e.g. rainforests), distinct from named subjects like Science or French.

**Core concept — Topic, learning objective, and lesson:** a **topic** (e.g. "rainforests," "Thomas Becket") is the umbrella Jen actually plans around, and it can span multiple subjects at once. A topic comprises a set of **learning objectives**, each tied to a subject. **Lessons** are the scheduled slots that deliver against one or more learning objectives — a single lesson can cover several objectives, and not every objective planned for a lesson necessarily gets covered in the time available. This model is what makes two things possible:

- **Curriculum coverage** is simply "for this topic, which objectives have a lesson (or trip) that's delivered them, and which haven't yet" — a gap is a specific undelivered objective, not a vague impression.
- **Mid-week deviation:** if a lesson is cancelled, moved, or doesn't finish covering what it planned to, Jen can discuss it through the same chat and the assistant — because it knows the objective graph — can propose concrete options: push the outstanding objective onto a specific later lesson, split it across two, or free up time by reassigning/cancelling a different lesson. Jen decides; the assistant proposes.

**Events (including trips):** an **event** is any scheduled occurrence outside the normal lesson timetable — planned and discussed through the same chat interface, including brainstorming what happens at it. A **trip** is one kind of event (e.g. Kent Life for a Roman reenactment, or Canterbury Cathedral when studying Thomas Becket): it *may* be linked to one or more of a topic's learning objectives — and count toward covering them, the same way a lesson does — but doesn't have to be, since some trips are enrichment without a formal curriculum tie. Other event types — Sports Day, the Christmas play, and similar whole-school occasions — never carry learning objectives at all; they're simply things that occupy a slot on the calendar and may still be worth discussing/planning (activities, logistics) through the same chat. How detailed any event or trip record needs to be (logistics, cost, risk assessment, parental consent, etc., beyond activity planning) is deliberately left open until v1's core planning features are up and running — see §8.

**Layout:** chat on one side, a viewer pane on the other — with no tabs and no independent navigation of its own. Jen asks for what she wants in the chat ("what topics do I have planned", "show me topic Maths — Division", "show me this week's calendar") and the viewer pane renders whatever that answer produced: a markdown-style document for topics and lessons, or a calendar image for a week. A topic document shows its summary, learning objectives with status, its lessons with status, and any freeform notes saved against it; a lesson document shows the differentiated plan text (all three tiers) with its teaching deck linked inline underneath — the deck is never a separate thing to browse, since it's always read in the context of its lesson. Items inside a rendered document (a topic name, a lesson title) are tappable shortcuts that re-ask the equivalent question, so Jen isn't forced to retype something she could see and tap instead — but they're a convenience on top of the conversational model, not a parallel menu system. The same pane is used for the pre-lesson review (see below), just scoped to a single upcoming lesson's document.

**Visual style — chat + viewer shell (confirmed against mockups 2026-08-09):** the current implementation is a bare, unstyled flex layout (system-ui font, plain borders, no visual hierarchy). Replace it with a more polished, restrained interface along these lines:

- A slim header bar across the top of the app shell: app name ("Teaching assistant") on the left, a small connection-status indicator on the right (dot + "Connected"/"Offline", reflecting SSE connectivity). Header background is a light purple/mauve tint in light mode, a deeper purple fill in dark mode — distinct from the neutral surfaces used elsewhere in the app.
- Chat pane: Jen's own messages render as right-aligned rounded bubbles (light neutral background, thin border); the assistant's replies render as plain left-aligned flowing text with no bubble, set in the app's serif "voice" font, since they read more like a short document than a chat log. The in-progress status line (e.g. "Checking curriculum coverage…") stays a small muted, italic line with a small static dot, not a spinner. The message input is a full-width rounded pill with a circular purple send button at the right edge (replacing the current plain text input and button), containing a small hand-drawn yellow sunflower icon (eight petals around a dark amber centre) rather than a standard arrow glyph — not available in the standard icon set, so implemented as a small inline custom SVG rather than an icon-font reference.
- Viewer pane: rendered documents get real visual hierarchy instead of raw markdown-to-HTML — a muted eyebrow label (e.g. "Topic"), a bold title, a muted summary line, then objectives as rows with a small colour-coded subject tag chip (same subject colour categories as the calendar, above) plus a status pill (delivered = green tint, pending = amber tint, matching `ObjectiveStatus`). Lessons render as a tappable list with a trailing chevron rather than plain underlined links — the underlying tap behaviour (re-asks the equivalent question, see "tappable shortcuts" above) is unchanged.

This is a visual/styling change only — no change to the interaction model, tool surface, or data model. Implementation (the actual CSS/TSX in `client/src/App.css` and `App.tsx`) is technical-spec work, not concept work — happens in the Claude Code session.

**Calendar as a rendered image:** the calendar is not an interactive grid Jen browses — it's a cached image per week (times down the side, days across, matching her actual timetable), regenerated only when a slot or event for that week actually changes, and served on request ("show me this week's calendar"). This keeps the calendar's look consistent and cheap to produce, at the cost of not being tappable itself — drilling into a specific day or event still happens by asking in chat, same as everything else.

**Visual style (confirmed against mockups 2026-08-09):** each cell is colour-coded by category — core subjects (Maths, English, Science), Topic slots, specials (PE, French, RE, Computing, Art), and routine/admin slots (Registration, Worship, Whole Class Reading, Spelling, Break, Lunchtime, Accelerated Reader) — with a small legend, rather than a plain uncoloured grid. This is the standard base look for every week's calendar render, both the prototype's live HTML version and the eventual cached-image version.

**Pre-lesson review & delivery:** 1–2 days before a scheduled lesson, the app surfaces a summary and the deck in the viewer pane. From that review, Jen sends the deck to her work email on demand (no scheduled/automatic sending in v1).

## 4. Feature scope

| Feature | In v1? | Notes |
|---|---|---|
| Conversational planning (topic → learning objectives → lesson-by-lesson), across subjects | Yes | Single chat interface; see §3. Also serves the "brainstorming" need — there is no separate brainstorming tool. A topic can span multiple subjects; a lesson can cover multiple objectives. |
| Timetable/calendar management via chat | Yes | Natural-language schedule setup and edits update the calendar directly. |
| Mid-week deviation & objective rebalancing | Yes | Handles cancelled/moved lessons and lessons that don't fully cover their planned objectives. Assistant proposes options (push the objective to a later lesson, split it, reassign time from elsewhere); Jen decides. See §3. |
| Events (including trips) | Yes | Scheduled occurrences outside normal lessons, planned/discussed via the same chat. Trips are one event type and may optionally link to a topic's learning objectives; other event types (Sports Day, Christmas play, etc.) never carry learning objectives. Level of detail for the event/trip record (logistics, cost, risk assessment, consent, etc.) is explicitly deferred — see §8. |
| Calendar view | Yes | Standalone vs. syncing with an existing calendar (Outlook/Google) not yet decided. |
| Teaching decks (lesson slides) | Yes | Export format not locked in — leaning towards something PowerPoint-compatible for school-system fit, but an HTML-based deck format is also on the table. Decide before/during technical spec. |
| Differentiation (high / medium / low) | Yes | Tailored versions of a lesson per tier. Uses abstracted group labels/descriptors only (e.g. "Group B — needs visual scaffolding") — see privacy constraint below. |
| Prescribed-text grounding (e.g. English) | No — v2 | Deferred alongside its copyright open question — see Non-goals. |
| Curriculum coverage view | Yes | Rolling view of which National Curriculum objectives have been covered/planned, per subject, across the year. |
| Cross-subject linking | Yes | Surfaced proactively *during* planning conversations (e.g. flagging that a geography lesson shares a term theme with a science lesson), not just after the fact. |
| Reusable asset library | Yes | Texts, worksheets, links, and other resources referenced during planning are tracked as reusable assets tied to lessons/themes, not lost inside a single conversation. Expected to be substantially built out by the end of year one. |
| Year-over-year reuse | Yes | Once a first full year is complete, a new year assumes the previous year's plan as the default starting point (same theme/lesson structure), which Jen then revises rather than rebuilding from scratch. |
| Revisit/update existing plans | Yes | First-class action, not an edge case — plans and their decks/calendar entries can be reopened and amended. |
| Email finished plans/decks to Jen's work account | Yes | On-demand only for v1 (she triggers the send per document). |
| Offline mode | No — v2 | See Non-goals. v1 requires connectivity to the home server. |
| Marking support (photo of student work) | No — v2 | See non-goals. |
| Cross-school plan review | No — v2 | See non-goals. |

## 5. Privacy & safety constraints

**Jurisdiction: UK.** UK GDPR applies to any personal data the app stores about students. The ICO's Age Appropriate Design Code applies to services "likely to be accessed by children" — since this app is strictly teacher-facing with no student use, the AADC does not apply to v1. Revisit this if v2's marking feature or any other change introduces student-facing use.

**Standing design principle (not just a v1 limitation): no child personal data ever reaches an AI/LLM prompt.** Concretely:
- Differentiation content is generated/edited using abstracted tier labels and descriptors (high / medium / low, with need-based notes), never student names or identifying details.
- This principle is expected to carry into v2's marking feature as well — student work handled there should be anonymised/pseudonymised before anything reaches an LLM.
- Because of this, v1 is expected to involve little or no student personal data at all — the app's content is subject/curriculum/lesson material authored by Jen, not records about individual students. (Open question: confirm whether v1 needs to store *any* per-student data — see §6.)

**Copyright (distinct from the privacy question above):** prescribed texts used for English lessons are typically copyrighted books. UK copyright has a "fair dealing" exception for education, but it's narrower than commonly assumed and predates the idea of sending full texts to a third-party AI API. Likely fine for excerpts/quotes a conversation actually needs; providing entire books wholesale to an LLM API is murkier and needs a real answer before this ships — moot for v1 since prescribed-text grounding is deferred to v2 (see Non-goals), but needs resolving before that feature is built.

**Data retention & institutional constraints:** not yet settled — low priority while v1 stores little to no student data, but worth a pass once §6's open question is resolved.

## 6. Deployment & access

- **Self-hosted at home**, not a third-party cloud service — Jen's data and the app itself run on a home server under direct control, rather than a vendor's infrastructure.
- **Access from any of Jen's devices** (iPad, iPhone, occasionally the Windows laptop) over a private network (e.g. Tailscale-style mesh) rather than exposing the server to the open internet.
- **Offline-first client:** deferred to v2 (see Non-goals) — v1 requires connectivity to the home server. When built, this means a local cache of recent plans, decks, and calendar data on-device, syncing with the home server whenever a connection is available, with the app remaining usable in a reduced/read-cached form when the server or network is unreachable.
- **Server backups:** since the home server becomes the sole authoritative copy of a year's (and eventually multiple years') planning work, it needs real backups.

(Exact tech stack — client framework, sync mechanism, server platform, backup approach — is a technical-spec decision for the Claude Code session, not settled here. This section captures the product-level requirements those decisions need to satisfy.)

## 7. Rough module boundaries

Not final architecture — just enough to hand to the technical spec. Candidates, based on the feature scope above:

- **Conversational planning engine** — the single chat interface covering brainstorming, lesson planning, timetable/calendar management, and trip planning (§3). Likely the central orchestrator that the other modules sit behind.
- **Topic / learning objective model** — the underlying data concept (topic → learning objectives tagged to subjects → lessons/trips that deliver against them, many-to-many) that the coverage view and mid-week deviation handling both depend on.
- **Events** — scheduled occurrences outside normal lessons (trips, Sports Day, the Christmas play, etc.), with their own (initially light) record and activity-planning conversation. Trips are the subtype that can optionally link to the topic/objective model; other event types never do.
- **Differentiation** — tier-based (high/medium/low) tailoring layer on top of planning content, using abstracted labels only.
- **Prescribed-text grounding** *(v2)* — ingesting/referencing source texts (e.g. English set texts) into planning conversations.
- **Curriculum coverage tracker** — rolling view of National Curriculum objectives covered per subject/year.
- **Cross-subject linking** — surfacing shared-theme connections across subjects during planning.
- **Deck generation/export** — turning a lesson plan into a teaching deck.
- **Calendar/timetable** — schedule structure and lesson scheduling, editable via chat.
- **Resource/asset library** — reusable texts, worksheets, links tied to lessons/themes.
- **Year-over-year templating** — carrying forward a completed year's plan as the next year's default starting point.
- **Delivery/export** — on-demand email of finished plans/decks to Jen's work account.
- **Client sync layer** *(v2)* — offline-first local cache + sync with the home server.
- **Hosting/server** — home-server deployment, private network access, backups.

(Marking and cross-school review are v2 and not included here — they'll add their own module(s) when scoped. Prescribed-text grounding and the offline client sync layer are also v2 — see Non-goals.)

## 8. Open questions

- **Does v1 need to store any per-student data at all** (even anonymised tier membership, e.g. "which students are in the low-tier group"), or is everything kept at the abstract tier-label level with no persistent link to actual students? *(Resolved in `technical-spec.md`: no student data anywhere in the model.)*
- **Prescribed-text copyright:** how much of a source text can reasonably be provided to an LLM API for planning purposes — full text, excerpts only, or something in between? May need a school-policy or licensing check, not just a technical answer. Not blocking for v1 since the feature is deferred to v2, but needs an answer before that feature is built.
- **Event/trip record detail:** deliberately deferred. Jen would like trips fully planned eventually (activities, logistics, cost, risk assessment, consent), but that may be more than v1 needs — decide the actual scope of the event/trip record once v1's core planning features are up and running, not before. Whether non-trip events (Sports Day, Christmas play) need any structured record at all, beyond occupying a calendar slot, is also open.
