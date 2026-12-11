# Prototype Checklist — Year 4 Teacher Assistant

*Status: written 2026-08-09, for handoff to Claude Code. Purpose: the
shortest path to a working, end-to-end prototype — not full v1 feature
completeness. See `technical-spec.md` for the target architecture and full
tool surface; this file scopes down to a thin vertical slice that proves
the whole pipeline works, then lists what's still missing beyond that.*

## Where things actually stand right now

*Updated 2026-08-09, after Phases 0/1/2 and most of Phase 4 below were
built and smoke-tested against the real Anthropic API. Original
pre-work snapshot preserved in git history if needed.*

- `curriculum` and `timetable` are real, working modules — repositories,
  services, and the tool implementations listed in Phase 1. `assets`,
  `events`, and `delivery` are still empty `package-info.java`-only
  packages, deliberately (see "Deliberately deferred").
- `agent` is a real, working manual Claude tool-use loop (not
  `BetaToolRunner` — see Phase 0's note), with a system prompt, an SSE
  chat endpoint, and in-memory (not persisted) conversation history.
- `client/App.tsx` is a real chat + viewer shell, not a placeholder —
  streams the SSE endpoint and renders markdown with tappable shortcuts.
- Flyway owns the schema, and one `app` container serves both the client
  and the API, with a nightly `backup` service (Phase A of the next phase
  plan below, done 2026-12-10).

## Phase 0 — Plumbing that everything else depends on

Nothing below this is useful until these exist:

- [x] Repository layer (Spring Data JPA) for `AcademicYear`,
      `TimetableTemplate`/`Slot`/`Holiday`, `Subject`/`LearningObjective`,
      `Topic`/`TopicObjective`/`Lesson`/`LessonObjective`. (`Asset`,
      `Event`/`EventObjective`, and `CalendarWeekRender` skipped — still
      deferred, see below.)
- [x] `agent` module: wired up the Anthropic Java SDK — **as a manual tool
      loop, not `BetaToolRunner`**. Deviation from this checklist, made
      deliberately: the runner instantiates tool classes via
      reflection/Jackson per call, which doesn't fit tools needing
      injected Spring-managed services (repositories, the curriculum/
      timetable services). A plain loop gives full control over dispatch
      into those beans. See `AgentChatService`'s javadoc and the
      decisions-log entry below. System prompt and conversation/session
      handling done (in-memory only — see "Deliberately deferred").
- [x] One controller exposing the chat endpoint over SSE
      (`ChatController`, `/api/chat/stream`).
- [x] Real migration tool (Flyway) — done 2026-12-10, see Phase A below.

## Phase 1 — Thin vertical slice of tools

Enough to prove topic → lesson → coverage → rendering works end to end.
Full tool list is in `technical-spec.md` §5 — this was deliberately a
subset, now built and verified against the real API (see Phase 4):

- [x] `set_timetable_template`, `generate_slots_for_year`, `add_holiday`
- [x] `create_topic`, `create_learning_objective`,
      `add_objective_to_topic`, `create_lesson`, `update_objective_status`
      — plus, found necessary beyond this list while building/testing:
      `create_academic_year`, `get_current_academic_year` (no other way
      to discover an existing year's id — surfaced by the Phase 4 smoke
      test), `create_subject`, `update_topic`, `update_topic_notes`,
      `update_lesson`, `link_lesson_objective`.
- [x] `list_topics`, `render_topic_detail`, `render_lesson_detail`.
- [x] `render_week_calendar` — HTML/markdown table, live from that week's
      `Slot` rows. No caching, no image, no `CalendarWeekRender`
      involvement — as scoped.

## Phase 2 — Client

- [x] Chat pane: message list, input, connects to the SSE endpoint
      (`fetch` + manual SSE parsing — `EventSource` can't send a POST
      body), streams tool-call status and the final reply.
- [x] Viewer pane: renders the markdown documents via `marked`, with
      topic/lesson names as tappable `app:topic:<id>`/`app:lesson:<id>`
      links that re-send the equivalent chat message on click, per the
      decisions-log entry on dropping tabs.
- [ ] Viewer pane image display for `get_week_calendar_image` — moot for
      now; N/A while the calendar renders as markdown, not an image.

## Phase 3 — Deployment closes the loop

- [x] Client in Docker Compose — done 2026-12-10 as part of the `app`
      image instead of a separate service (see Phase A below).
- [x] Confirm `docker compose up -d --build` boots cleanly end to end —
      done 2026-12-10 (Phase A below).

## Phase 4 — Prove it

- [x] Manual smoke test against the real Anthropic API and a local
      Postgres: created an academic year/subject/topic/objective, linked
      it, generated a full differentiated lesson (all three tiers) in a
      follow-up turn in the *same* session (confirming conversation
      continuity), set up a timetable, generated ~700 slots for the year,
      and rendered a specific week's calendar. All via natural
      conversation, not direct tool calls — Claude correctly sequenced
      multi-step tool chains (e.g. checking `get_current_academic_year`
      before reusing vs. creating a year) without being told the exact
      order each time.
- [ ] Basic automated coverage for the tool-calling loop and the
      repository/service layer. Not done this pass — the manual smoke
      tests above are the only verification so far.

## Next phase plan (agreed 2026-12-10)

*From a review of the working prototype with Lodi. Decisions behind it are
in `decisions-log.md` (2026-12-10). Phases run in order: A comes first
because every later phase adds tables, and those should be Flyway
migrations, not `ddl-auto` changes.*

### Phase A — Foundations

- [x] Flyway: a `V1` baseline migration matching the current schema;
      switch `ddl-auto` to `validate`. Existing `ddl-auto` databases are
      marked as V1 on first start (`baseline-on-migrate`), not recreated.
      Verified on both an existing and an empty database.
- [x] One container: multi-stage `backend/Dockerfile` builds the React
      client and Spring Boot serves it as static files. No separate
      client container, no nginx. Build context is now the repo root.
- [x] Confirm `docker compose up -d --build` boots cleanly end to end.
      Verified from a fresh volume: migration ran, UI and PWA files
      served on :8080, and a real chat turn ran six tools and rendered
      the topic.
- [x] Nightly `pg_dump` backup of the database (product-spec §6): a
      `backup` compose service, 02:00 Europe/London, 14 days kept in
      `./backups`. A dump was restored into a scratch database and
      checked. **Off-box copy still open**: destination undecided (§6).
- [x] Rewrite `README.md`: it still describes a spec-only project.

### Phase B — Chat quality

- [x] Save conversations and their messages in Postgres (new tables via
      Flyway), replacing the in-memory `ConversationStore`. Stored blocks
      kept exactly as received, so web search results replay correctly.
- [x] Sidebar of past chats, like ChatGPT/Claude.ai: "New chat", past
      chats newest first grouped by date, automatic short titles, rename,
      delete. A slide-over drawer on iPad/iPhone, can stay open on wide
      screens. Opening an old chat lets Jen read it and carry on.
- [x] Stream Claude's reply token by token over the existing SSE endpoint.
- [x] Turn thinking on; raise `MAX_TOKENS`; handle `stop_reason:
      max_tokens` so a long lesson plan is never saved half-written.
- [x] Prompt caching on the fixed system prompt and tool list.
- [x] Shorten old viewer pages in replayed history to a one-line note
      (e.g. "[showed calendar for week of 7 Dec]").
- [x] Per-request snapshot after the cached system prompt: today's date,
      current academic year, active topics, this week's scheduled lessons.
- [x] Strengthen the system prompt with UK Year 4 teaching guidance and a
      standard lesson-plan structure.
- [x] Add Anthropic's `web_search` server tool (already in
      `technical-spec.md` §5, never built). Max 5 searches per turn.
- [x] Also: model moved to `claude-sonnet-5-5` (override with
      `ANTHROPIC_MODEL`); chat titles use `claude-haiku-5-5`. Verified
      against the real API: multi-step setup turn, a follow-up in the same
      chat that searched the web and saved a cited note, reopening the chat
      after a restart, and the sidebar at desktop and iPad widths.

### Phase C — Calendar

- [x] Slot types become data Jen can change through the chat (add Music,
      give History its own slot, rename, recolour by category), replacing
      the fixed `SlotType` enum. Each type carries its category, so the
      calendar and objective-chip colours keep coming from one place.
      Migration converts existing template slots and slots.
- [x] `schedule_lesson` tool sets `Lesson.slot`; the calendar cell shows
      subject and title, e.g. "Science: Habitats L2".
- [x] Fix the week grid for periods that run long (Monday's 1:50–3:00
      Science spans the 1:50 and 2:30 rows instead of getting its own).
- [x] Show holidays and INSET days by name, not as blank columns.
- [x] `generate_slots_for_year` safe to repeat (no duplicate slots).
- [x] Adding a holiday after generation removes that range's slots, and
      says which scheduled lessons it displaced.
- [x] Apply a timetable change from a chosen date onwards.
- [x] A way to look up the saved timetable template again.
- [x] Mid-week tools from §5: `cancel_slot`, `reschedule_lesson`,
      `query_available_slots`, `get_remaining_capacity`,
      `unlink_lesson_objective`.
- [x] Also: `get_topic_objectives` (ids for topics made in an earlier
      chat), `unschedule_lesson`, one transaction per tool call. Verified
      through real chats: Jen's timetable set up from one message, INSET
      day and half term added, a lesson scheduled and linked, and the
      weeks of 4 and 11 January rendered correctly in the browser.

### Phase E — Phone layout

- [x] A layout for iPhone: chat full screen, the viewer opening as a
      sheet when there's something to show, the calendar readable at
      phone width. Done last, once Phase D's deck screen exists.
      Below 700px wide: viewer slides up when the assistant shows
      something, "Done" closes it, "View" in the header reopens it; the
      calendar scrolls sideways; 16px input (no iOS zoom), safe-area
      padding, `100dvh`. Checked at 390×844 and unchanged at desktop.


- [x] Master upload, download and reset from a "Slide template" section
      in the sidebar (any .pptx with a slide master; non-PowerPoint files
      are refused with a plain message). Built-in default is a plain 16:9
      master. Verified: Claude built an 11-slide deck with speaker notes
      through the chat, rendered on the built-in master and on an
      uploaded one (its background carried through), downloadable from
      the lesson page.

### Phase E — Phone layout

- [x] A layout for iPhone: chat full screen, the viewer opening as a
      sheet when there's something to show, the calendar readable at
      phone width. Done last, once Phase D's deck screen exists.
      Below 700px wide: viewer slides up when the assistant shows
      something, "Done" closes it, "View" in the header reopens it; the
      calendar scrolls sideways; 16px input (no iOS zoom), safe-area
      padding, `100dvh`. Checked at 390×844 and unchanged at desktop.

### Phase D — Lesson decks

- [ ] A master deck template (`.pptx`) stored by the app, which Jen can
      replace with a new version at any time; every deck is built from
      whichever master is current.
- [ ] Claude writes slide content as structured data; the server builds
      the `.pptx` from the master with Apache POI and stores it against
      the lesson.
- [ ] Deck shown and downloadable from the lesson's viewer page.

### Sunday parent update (added 2026-12-11)

- [x] Events through the chat (`create_event`, `update_event`,
      `delete_event`, `list_events`), shown in an Events row on the week
      calendar and in the per-message context.
- [x] Messages for parents shown as a card with Share to WhatsApp and Copy.
- [x] Sunday 7pm job drafts the week's update as a new chat, skipping
      weeks with no school days; on/off switch in the sidebar.
- [x] Phone reminder (Web Push) when the draft is ready; tapping it opens
      that chat. Verified with a test receiver that decrypted the message
      and checked its signature. Not yet tried on a real iPad: it needs
      the app on an https address.

### Not in this phase

- Emailing lesson packs: Phase 2, including the choice of email service.
- Automated/functional tests: approach to be discussed before building.
- Spring AI: revisit later, when the asset library needs document search.
- Still deferred: asset library, `clone_year`, cached calendar image,
  linking events to objectives (`link_event_objective`).

## Deliberately deferred past "prototype"

Not needed to prove the architecture works, even though they're real v1
scope per `technical-spec.md` §5 — call these out explicitly so Claude Code
doesn't try to build all of v1 before the prototype is running:

- **Calendar-as-cached-image** (`get_week_calendar_image`,
  `CalendarWeekRender`, §3/§5). The prototype renders the calendar as HTML
  (`render_week_calendar`) instead — same tool-call/rendering pipeline as
  everything else, no caching, no staleness tracking, nothing binary to
  serve over REST. Add the PNG-caching version later, once the HTML
  layout has actually been used and settled; that's also when the open
  question of *how* to render an image (Java 2D vs. an HTML-to-image
  pipeline, possibly shared with `delivery`'s eventual deck rendering)
  needs answering — not before.
- Mid-week deviation tools (`cancel_slot`, `reschedule_lesson`,
  `query_available_slots`, `link_lesson_objective`/`unlink_lesson_objective`)
- Events/trips (`create_event`, `link_event_objective`) and their
  slot-cancelling side effects
- Assets (`add_asset`, `generate_asset`, `search_assets`)
- `delivery` module entirely — HTML deck rendering, PPTX/PDF export,
  `email_lesson_pack`, SMTP relay setup
- `clone_year` (irrelevant until a first year is actually complete)
- Full three-tier differentiation content quality — the prototype just
  needs `Lesson.planContent` to exist and render, not to be pedagogically
  polished
- Anything in `feature-backlog.md` (offline mode, prescribed-text
  grounding, marking, reporting, cross-school review) — all already
  deferred past v1, let alone the prototype
