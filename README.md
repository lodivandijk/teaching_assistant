# Year 4 Teacher Assistant — Project Kickoff

*This file is the orientation doc for this project. Read it first each time you come back after a gap.*

## What this project is for

This is the **concept and spec workspace** for the Year 4 teacher assistant. Nothing gets implemented here — the output of this project is a pair of spec documents that get handed to Claude Code, which does the actual build.

Workflow, agreed 2026-08:

1. **Here (Cowork project)** — open-ended conversation to nail down the concept, scope, and constraints. Output: `docs/product-spec.md`.
2. **Claude Code, single session** — reads the product spec, works out architecture/module boundaries, scaffolds the repo. Output: `docs/technical-spec.md` plus initial project structure. This is also where Claude Code's plan mode is actually useful, since by this point there's a real decision to ground against.
3. **Claude Code, agent teams** — once module boundaries are real and independent, parallel teammates build them out. Each teammate needs to be handed relevant spec excerpts directly in its spawn prompt — teammates don't inherit conversation history, only `CLAUDE.md`, MCP servers, skills, and whatever's in the spawn prompt.

Why the spec files matter so much: neither Claude Code nor agent teammates see this conversation. The spec is the only thing that survives the handoff, so it needs to be self-contained — write it as if the reader has none of this chat's context, because they won't.

## Project instructions (paste into this Cowork project's Instructions field)

```
This project is for concept and spec work only. Do not write implementation
code here — produce or update the markdown files in docs/ instead
(product-spec.md, technical-spec.md, decisions-log.md). At the end of any
session where a real decision was made, append a dated entry to
docs/decisions-log.md before finishing.
```

## Folder structure

```
/
├── README.md                 (this file)
└── docs/
    ├── product-spec.md       what it does and why — written here
    ├── technical-spec.md     how it's built — written later, in Claude Code
    ├── decisions-log.md      dated log of decisions + rationale, ongoing
    ├── feature-backlog.md    post-v1 features + Jen's usage feedback intake, ongoing
    └── prototype-checklist.md   path to a working prototype, checked against actual repo state
```

Keep `src/` (or any code) out of this folder until Claude Code creates it in step 2 — this folder stays spec-only.

## Conversation roadmap for the concept phase

Work through these roughly in order; each one changes the next, so don't skip ahead to features before scope, or to scope before constraints:

1. **Problem framing** — who's the actual user (just the teacher, or students too?), what's the pain point, what does success look like.
2. **Feature scope** — what's in v1, what's explicitly out.
3. **Constraints** — do this earlier than feels natural. In particular: does any student data ever reach the assistant or an LLM API, or is this strictly teacher-facing with no student PII? That answer reshapes the architecture, so settle it before scope feels "final." Also worth confirming which jurisdiction's child-data rules apply (schooling terminology suggests non-US — worth confirming which one) if student data is in scope at all.
4. **Rough module boundaries** — not final architecture, just "this probably splits into N pieces" — this is what step 2 (Claude Code) will formalize, and what step 3 (agent teams) will eventually parallelize across.

## Working agreements

- Decisions get written down. If a session ends with a real decision, log it in `docs/decisions-log.md` with a date and the reasoning — that's what saves you from re-litigating the same question after a two-month gap. Project memory helps informally, but the log is the durable record.
- `product-spec.md` describes current-state truth (what we've decided), not a transcript of how we got there — keep the log for the "why."
- Treat this folder as a normal git repo from day one (`git init` here even though it's just docs) so the spec's evolution is trackable over time.

## Next step

Start the conversation at "Problem framing" above whenever you're ready — no need to re-explain the workflow, it's captured here.
