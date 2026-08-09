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
- Still true, unchanged from the original snapshot: no migration tool
  (still `ddl-auto: update`), `docker-compose.yml` still has no `client`
  service.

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
- [ ] Real migration tool (Flyway) — still on `ddl-auto: update`. Not
      done this pass; flagged as the most overdue remaining item.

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

- [ ] Add a `client` service to `docker-compose.yml` (needs a
      `client/Dockerfile` — doesn't exist yet). Not done this pass.
- [ ] Confirm `docker compose up -d --build` boots cleanly end to end.
      Not done this pass — verified via `./gradlew bootRun` + `npm run dev`
      locally instead (see Phase 4).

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
