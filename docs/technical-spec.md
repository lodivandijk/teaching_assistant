# Technical Spec — Year 4 Teacher Assistant

*Status: v1 technical design complete. Written in a single Claude Code plan-mode
session following on from `product-spec.md`. This document is self-contained —
it should be readable without the conversation that produced it. See
`decisions-log.md` for the dated rationale behind each choice below.*

## 1. Architecture overview

This is an **agent with tools and durable memory**, not a CRUD application
with a chatbot bolted on. The intelligence and the actions — planning topics,
writing lesson content, updating the calendar, tracking curriculum coverage,
proposing replans — live in a Claude-driven conversation loop. The UI is chat
plus a single viewer pane with no independent navigation of its own: there
are no tabs, no lesson-list browsing UI, no calendar UI. Jen asks for
whatever she wants ("what topics do I have planned", "show me topic Maths —
Division", "show me this week's calendar") and the viewer pane renders
whatever the agent's last response produced — a markdown-style document for
topics, lessons, and (initially) the calendar too. Items inside a rendered
document (a topic name, a lesson title) are tappable shortcuts that re-ask
the equivalent question rather than requiring Jen to retype it; they are not
a parallel navigation UI, just a shortcut for typing. The calendar becomes a
cached image later (§5, `get_week_calendar_image`) — that's an optimization
on top of this, not a different way of asking for it.

```
┌─────────────────────────────────────────────────────────────┐
│  Client — React SPA (PWA)                                    │
│  Chat pane  ←→  Viewer pane (renders whichever markdown       │
│                  document or calendar image the agent's       │
│                  last turn returned — no independent nav)      │
└───────────────────────┬───────────────────────┬──────────────┘
                         │ SSE (chat, all        │ REST (dumb byte-serving
                         │ requests incl.        │ only — e.g. GET the cached
                         │ browsing)             │ calendar image the agent
                         ▼                       │ just referenced)
┌─────────────────────────────────────────────────▼──────────┐
│  backend — single Spring Boot monolith                       │
│                                                                │
│  agent module ──tools──▶  domain services (timetable,         │
│      │                    curriculum, assets, events)         │
│      │                         │                               │
│      ▼                         ▼                               │
│  Anthropic Java SDK      core — JPA entities / repositories    │
│  (Claude Sonnet 5,             │                               │
│   BetaToolRunner)              ▼                               │
│                            Postgres                            │
└─────────────────────────────────────────────────────────────┘
                         reachable only via Tailscale
```

One access path for decisions, a second for raw bytes only:

- **Chat → the agent loop, for everything.** There is no separate no-LLM
  browsing path. Even "what topics do I have planned" is interpreted by the
  agent and answered with a tool call — deliberately, since this is a single
  low-volume user and the cost/latency of routing routine lookups through
  Sonnet is negligible (a single tool-call turn), while a second parallel
  path was extra surface area for no real benefit at this scale.
- **Plain REST, but only for serving bytes the agent already decided to
  show.** Once the calendar is a cached image (§5, later), the agent's
  answer references an image ID and the client fetches the bytes via a
  dumb `GET` — not a browsing shortcut, just avoiding round-tripping binary
  data through the model. Until then, there's nothing binary to serve: the
  calendar renders as HTML like everything else, so this REST path isn't
  needed for the prototype at all — SSE carries everything.

## 2. Module boundaries

The backend is one deployable Spring Boot application — no microservices, no
API gateway. Nothing about a self-hosted, single-user system justifies that
complexity. Internally it's organized into packages under
`com.teachingassistant`, in three tiers:

**Tier 1 — foundation (sequential; everything else depends on this)**
- `core` — the JPA entities (§3) and base REST scaffolding. This is the
  fixed contract every other module builds against.

**Tier 2 — domain modules (parallelizable once Tier 1 exists)**
- `timetable` — `TimetableTemplate`/`TemplateSlot`, `Slot`, `Holiday`;
  schedule setup, slot generation, availability queries
- `curriculum` — `Subject`, `CurriculumStatement`, `LearningObjective`,
  `Topic`, `TopicObjective`, `Lesson`, `LessonObjective`; planning and
  coverage — the largest module
- `assets` — `Asset`; upload, generation, search
- `events` — `Event`, `EventObjective`; thin dependency edges into
  `curriculum` (objective linking) and `timetable` (auto-cancelling slots)
- `client` (separate codebase, React) — only depends on the chat SSE
  contract plus the narrow image-serving REST path (§1), not backend
  internals, so it can proceed in parallel with all of the above once those
  shapes are drafted

**Tier 3 — integration (sequential; needs Tier 2 to exist)**
- `agent` — the Claude tool-use loop, system prompt, conversation/session
  handling; wraps Tier 2 services as tools
- `delivery` — email sending and deck rendering (HTML for the viewer,
  PPTX/PDF for export); needs `Lesson` finalized

This tiering is also the parallelization plan for future agent-team work:
Tier 1 is one focused pass, Tier 2 is up to five teammates working
concurrently against the now-fixed data model and API contract, Tier 3
integrates once those land. A teammate assigned to a Tier 2 package needs,
at minimum: the `core` entity definitions, the relevant slice of the tool
list (§5), and nothing else — they shouldn't need the full conversation
history that produced this document, only this spec.

## 3. Data model

Every entity below lives in `core`. IDs are UUIDs; timestamps use
`java.time`. Object references below stand in for foreign keys.

### Time & calendar

```java
class AcademicYear {
    UUID id;
    String label;              // "2026-27"
    LocalDate startDate;
    LocalDate endDate;
}

class Holiday {
    UUID id;
    AcademicYear academicYear;
    LocalDate startDate;
    LocalDate endDate;
    String label;               // "Half term"
}

class TimetableTemplate {
    UUID id;
    String label;
    List<TemplateSlot> slots;
}

enum SlotType {
    MATHS, ENGLISH, SCIENCE, PE, FRENCH, RE, COMPUTING, ART,
    TOPIC, REGISTRATION, WORSHIP, WHOLE_CLASS_READING,
    SPELLING, BREAK, LUNCHTIME, ACCELERATED_READER
}

class TemplateSlot {
    UUID id;
    TimetableTemplate template;
    DayOfWeek dayOfWeek;
    LocalTime startTime;
    LocalTime endTime;
    SlotType slotType;
}

enum SlotStatus { SCHEDULED, CANCELLED }

class Slot {
    UUID id;
    LocalDate date;
    LocalTime startTime;
    LocalTime endTime;
    SlotType slotType;
    SlotStatus status;
    TemplateSlot generatedFrom;   // nullable — manually added slots have none
}
```

`Slot` rows are materialized for the year from `TimetableTemplate`, skipping
any date inside a `Holiday`. They are the source of truth for capacity
queries — nothing is computed from a recurrence rule at query time.
`SPELLING`, `WHOLE_CLASS_READING`, `REGISTRATION`, `WORSHIP`, `BREAK`,
`LUNCHTIME`, and `ACCELERATED_READER` slots exist for calendar completeness
but never carry a `Lesson` — no planning happens for them.

```java
class CalendarWeekRender {
    UUID id;
    AcademicYear academicYear;
    LocalDate weekStart;         // Monday of the rendered week
    byte[] image;                // PNG, stored as Postgres bytea — small enough
                                  // that a second storage target isn't worth it,
                                  // and it rides along in the existing pg_dump backup
    Instant renderedAt;
    boolean stale;                // set true by any Slot/Event mutation touching this week
}
```

The calendar is never computed at request time. `get_week_calendar_image`
(§5) checks `stale` first: if false, it serves the cached `image` as-is; if
true (or no row exists yet for that week), it regenerates from that week's
`Slot`/`Event` rows, stores the new image, and clears `stale`. Any tool that
mutates a `Slot` or creates/edits an `Event` marks the `CalendarWeekRender`
row for that date's week `stale = true` — regeneration itself is always
lazy, on next request, not triggered eagerly by the write.

### Curriculum & subject

```java
class Subject {
    UUID id;
    AcademicYear academicYear;   // year-scoped — set up fresh each year
    String name;                 // "Maths"
    String description;          // scope/notes for the subject this year
    List<LearningObjective> objectives;
}

class CurriculumStatement {      // reference data — National Curriculum, not year-scoped
    UUID id;
    String subject;
    String keyStage;
    String yearGroup;
    String statementText;
    String code;
}

class LearningObjective {
    UUID id;
    Subject subject;
    String description;          // Jen's own wording, editable
    CurriculumStatement curriculumStatement;   // nullable — not every objective maps to the NC
}
```

`Subject` is re-created each academic year (seeded from `CurriculumStatement`
reference data where possible, then freely edited by Jen), rather than being
an evergreen entity — this keeps year-over-year cloning simple (clone the
whole `Subject` record) and matches how Jen actually sets up a year.

### Planning

```java
class Topic {
    UUID id;
    AcademicYear academicYear;
    String title;                // "Rainforest", "Maths — Division"
    LocalDate startDate;
    LocalDate endDate;
    String summary;               // short prose description, shown at the top of the rendered topic document
    String notes;                 // running freeform discussion the agent appends to on request — "note that for next year"
    List<TopicObjective> objectives;
    List<Lesson> lessons;
}

enum ObjectiveStatus { PENDING, DELIVERED, PARTIALLY_DELIVERED, SKIPPED }

class TopicObjective {
    UUID id;
    Topic topic;
    LearningObjective objective;
    ObjectiveStatus status;      // single source of truth for coverage
    String notes;
}

class Lesson {
    UUID id;
    Topic topic;
    String subject;              // which subject this specific lesson addresses
    String title;
    String description;          // short summary, distinct from the full plan
    String planContent;          // differentiation lives inline here
    String deckContent;          // slides live inline here
    Slot slot;                   // nullable — can exist unscheduled, mid-replan
}
```

`Topic` is the actual planning object, not `Subject` — a subject like Maths
is usually broken into a sequence of narrower, time-boxed Topics ("Maths —
Division" for three weeks, then "Maths — Subtraction"), each pulling in the
objectives it covers from the Subject's bank. A Topic usually draws
objectives from one Subject, but can be cross-cutting (Rainforest ← Geography
+ Art). `Topic` carries its own date range rather than belonging to a fixed
term, since it can span term boundaries.

`Topic.notes` is where "any other discussion saved against it" lives — free
text the agent appends to when Jen says something worth remembering that
isn't a structured field (a reflection after teaching a lesson, an idea for
next year). It's distinct from `TopicObjective.notes` (scoped to one
objective's coverage) and from `Lesson.planContent` (the plan itself) —
`Topic.notes` is the running discussion log rendered at the bottom of the
topic's document view.

Differentiation and the teaching deck are **not** separate entities —
`Lesson.planContent` and `Lesson.deckContent` hold them inline. Format export
(PDF/PPTX) is a rendering choice made from this stored content, not a
storage-format commitment.

### Delivery linking

```java
class LessonObjective {
    UUID id;
    TopicObjective topicObjective;
    Lesson lesson;
}

class EventObjective {
    UUID id;
    TopicObjective topicObjective;
    Event event;
}
```

Plain join tables — no polymorphism, no separate status. `TopicObjective`
is the only place `status` is stored; these tables just record which
`Lesson` or `Event` is delivering which objective. One `Lesson` can link to
many objectives, and one objective can be covered across several lessons
(e.g. redistributed after a cancellation) — that's exactly why these are
join tables and not single foreign-key fields.

**Mid-week deviation is a conversation, not a stored operation.** When a
lesson is cancelled or an objective doesn't finish, there's no dedicated
"replan" entity — the agent composes `cancel_slot` →
`query_available_slots` → `reschedule_lesson` → re-links via
`link_lesson_objective`/`unlink_lesson_objective` → `update_objective_status`,
proposes options, and Jen decides. The mechanism lives in the tool surface
(§5), not the schema.

### Events

```java
class Event {
    UUID id;
    String title;
    LocalDate date;
    LocalTime startTime;         // nullable — trips are often all-day
    LocalTime endTime;           // nullable
    String notes;
}
```

Deliberately simple — a calendar entry with notes, kept outside the
`Slot`/timetable system entirely. Creating an `Event` auto-cancels any
overlapping `Slot`s for that day (matching the event's times if given,
otherwise the whole day). Objective linking is optional, via
`EventObjective` — trips may tie to curriculum objectives; whole-school
events (Sports Day, the Christmas play) typically don't.

### Assets

```java
class Asset {
    UUID id;
    String title;
    String content;              // text/markdown, or a file reference
    String description;          // auto-generated context, for search when unlinked
    Lesson lesson;                // nullable
}
```

No direct link to `Topic` or `Subject` — "show me the maths resources" or
"show me the rainforest resources" both resolve by joining through
`lesson.subject` / `lesson.topic`. `lesson` is nullable because Jen may drop
a file into the chat before deciding which lesson it belongs to; when that
happens, `description` (auto-generated by the assistant from the context the
asset was added in) is what makes it findable.

### What's deliberately absent

**No student data anywhere in this model** — not even anonymised tier
membership. Differentiation is expressed as prose inside `Lesson.planContent`
using abstract tier language, with no link to actual students. This is the
standing privacy principle from the product spec, satisfied structurally
rather than procedurally: there's no table that could leak student data
because there's no table that holds any.

## 4. Tech stack & rationale

| Layer | Choice | Why |
|---|---|---|
| Backend | Java 21 + Spring Boot | Matches existing team expertise directly; no technical reason to introduce a second language for a single-developer project |
| Persistence | Postgres via Spring Data JPA | Mature, well-supported pairing with Spring; simple backup story (`pg_dump`); room to grow across multiple years of data |
| Claude integration | Anthropic Java SDK, direct (not Spring AI) | This project is Claude-only — Spring AI's main benefit (provider portability) doesn't apply, and the raw SDK avoids lag on Claude-specific features that a cross-provider abstraction is slower to expose. Tool dispatch is a hand-written loop, not `BetaToolRunner` — the runner instantiates tools via reflection/Jackson per call, which doesn't fit tools needing injected Spring-managed services (see decisions-log, 2026-08-09) |
| Default model | Claude Sonnet 5 | Meaningfully cheaper than Opus 5 while still strong on conversational tool-use; cost-conscious default for a personally-funded project. Opus 5 remains available per-operation for anything that needs it |
| Client | React SPA, built as a PWA | One codebase for iPad, iPhone, and the occasional Windows laptop; installable to the home screen; offline caching via service worker + IndexedDB |
| Deployment | Docker Compose (app + Postgres) | Simple, reproducible, easy to redeploy on a home server |
| Network access | Tailscale only | No public exposure, no reverse proxy, no TLS certificate management — the private network boundary is the access control |
| Email delivery | SMTP relay (provider TBD) | Direct SMTP from a home-server IP will be spam-flagged by most providers, including the school's — needs a transactional relay or Jen's own account via an app password |

## 5. Tool surface

Most tools are Java methods over the Tier 2 domain services, dispatched to
Claude via a hand-written tool-use loop (`agent`'s `AgentChatService`/
`ToolDispatcher`, not `BetaToolRunner` — see §4). One exception is noted
below. Grouped by function:

**Planning**
- `create_topic`, `update_topic` — title, date range
- `create_learning_objective` — under a Subject, optionally linked to a `CurriculumStatement`
- `add_objective_to_topic` — creates a `TopicObjective`
- `update_objective_status` — pending / delivered / partially_delivered / skipped, + notes
- `create_lesson`, `update_lesson` — content, differentiation, deck, all inline
- `link_lesson_objective` / `unlink_lesson_objective` — direct control over the join table, used heavily during replanning

**Draft-then-persist, not a staging table.** There is no `Draft` entity —
while Jen is iterating on a topic or lesson conversationally (rendered as a
markdown-style document she can ask to change), that content only exists in
the conversation. The agent doesn't call `create_topic`/`create_lesson` or
`update_topic`/`update_lesson` until Jen confirms she's happy with it; that
tool call is the single point where the content is written to Postgres.
There's nothing to reconcile or clean up if she abandons a draft mid-edit —
it simply never got persisted.

**Timetable & calendar**
- `set_timetable_template` — natural-language schedule setup → `TemplateSlot` rows
- `generate_slots_for_year` — materializes `Slot` rows, respecting `Holiday`s
- `add_holiday`
- `reschedule_lesson` — moves a `Lesson` to a different `Slot`
- `cancel_slot`
- `query_available_slots` — open slots for a subject in a date range

**Coverage & queries**
- `get_topic_coverage`, `get_subject_coverage`
- `find_cross_subject_links` — topics/objectives overlapping in a date window
- `get_remaining_capacity` — unassigned slots for a subject in a date range

**Rendering** *(these are what the viewer pane actually displays — see §1;
there is no separate browsing/REST path)*
- `list_topics` — renders the topics-overview document (title, subject(s),
  lesson count, delivered/pending split); tapping a topic in the rendered
  document re-asks `render_topic_detail` for it
- `render_topic_detail` — renders one topic's full document: `summary`,
  objectives with status, lessons with status (tappable through to
  `render_lesson_detail`), and `Topic.notes`
- `render_lesson_detail` — renders a lesson's plan (all three differentiation
  tiers) with its deck linked inline underneath — the deck is never rendered
  as a standalone document
- `update_topic_notes` — appends to or edits `Topic.notes`, for when Jen
  wants something remembered against a topic that isn't a structured field
- `render_week_calendar` — **build this first.** Renders a week's grid as
  an HTML document straight from that week's `Slot`/`Event` rows, the same
  way `render_topic_detail` renders from `Topic`/`Lesson` — no caching, no
  image, nothing to mark stale. Cheap enough to recompute live every time
  at this data size. Times down the left, days (Mon–Fri) across the top;
  each cell colour-coded by category — core subjects, Topic, specials,
  routine/admin — per the mockup confirmed 2026-08-09 (`decisions-log.md`).
  This colour scheme is the standard base look, carried forward unchanged
  into `get_week_calendar_image` once that's built.
- `get_week_calendar_image` — **later, not needed for the prototype.** The
  cached-PNG version of the above, backed by `CalendarWeekRender` (§3).
  Only worth building once `render_week_calendar`'s HTML layout is settled
  from real use — swapping the tool's implementation without changing what
  it means to ask for "this week's calendar."

**Research** *(the one exception noted above: an Anthropic-hosted server
tool, not a Java method — Anthropic runs it and returns results in the same
API response, so there's nothing for `ToolDispatcher` to dispatch)*
- `web_search` (`web_search_20250305`) — `max_uses: 5` per turn, capped
  deliberately: billed at $10 per 1,000 searches plus standard token cost,
  on top of existing API spend, same cost-conscious framing as the Sonnet 5
  default (§4). First concrete use case: looking up National Curriculum
  content to seed `CurriculumStatement` — general-purpose beyond that.
  Response blocks (`server_tool_use`, `web_search_tool_result`) must be
  stored in `ConversationStore`'s history exactly as received, including
  each result's `encrypted_content` and each citation's `encrypted_index`
  — the API rejects the next turn if either is missing or modified.

**Events**
- `create_event` — auto-cancels overlapping slots
- `link_event_objective`

**Assets**
- `add_asset`, `generate_asset` — Jen uploads or asks the agent to create a resource
- `search_assets` — by subject/topic (via lesson) or free text against title/description

**Delivery & year setup**
- `email_lesson_pack` — renders plan + deck, sends on demand (no scheduled sending in v1)
- `clone_year` — clones Subjects/Topics/Lessons into a new `AcademicYear`, re-links objectives against the newly cloned Subject bank, regenerates `Slot`s fresh; `Asset`s are referenced, not copied

**System-prompt guideline, not a tool:** the agent explains concepts in
plain language whenever Jen seems unsure what something means or how to use
it — grounded in her own current data, not generic documentation. There is
no separate glossary or help UI; this is a behaviour, not a feature.

## 6. Deployment / runtime

- **Home server**, Docker Compose running the Spring Boot app (which also
  serves the built client), Postgres, and a nightly backup job.
- **Access**: Tailscale only. No public port exposure, no reverse proxy, no
  TLS certificate management — devices reach the app over the tailnet.
- **Backups**: scheduled `pg_dump` (the compose `backup` service, nightly at 02:00 into `./backups`) plus an off-box copy (not yet set up). Destination
  (external drive vs. a cloud target) is not yet decided — doesn't block
  the initial build. Cached calendar images (`CalendarWeekRender.image`,
  §3) live in Postgres too, so they're covered by the same `pg_dump` without
  a second backup target — a deliberate reason to store them as bytea
  rather than on disk or in object storage.
- **Offline mode**: deliberately not designed in at this stage. It's scoped
  as *read-cached only* (no offline planning — the agent needs the LLM API
  regardless), which makes it a purely additive client-side layer (service
  worker + IndexedDB) on top of whatever REST API exists, rather than
  something that reshapes the backend or data model. Build v1 first; add
  this once the API shape has settled from real usage.
- **Explicitly out of scope for v1**: calendar sync with Outlook/Google
  (standalone in-app calendar only), any in-app glossary/help UI beyond the
  agent's own conversational explanations, prescribed-text grounding for
  English lessons (no source-text ingestion — deferred to v2 along with its
  unresolved copyright question, per `product-spec.md`).

## 7. Notes for agent teams

Once Tier 1 (`core`) is stable, Tier 2 modules can be handed to separate
teammates in parallel. Each teammate's spawn prompt needs:

1. The `core` entity definitions (§3) — the fixed contract, verbatim.
2. The slice of the tool list (§5) relevant to their module.
3. This document's §1 (architecture) and §2 (module boundaries), so they
   understand where their module's boundaries are and what it must not
   reach into.

They do **not** need the conversation history that produced this spec —
this document is written to stand alone. Tier 3 (`agent`, `delivery`) should
not be started until the Tier 2 module(s) it depends on are functional,
since it wraps their services directly.
