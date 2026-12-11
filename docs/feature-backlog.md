# Feature Backlog — Year 4 Teacher Assistant

*Status: created 2026-08-01, as v1 moves into build. Purpose: track what gets
added feature-by-feature once v1 is running, plus a running intake for Jen's
real-world feedback as she actually uses the agent. This is not
architecture — see `technical-spec.md` for that, and `product-spec.md` for
current v1 scope. When an item here is actually picked up for a release, it
moves into `product-spec.md`/`technical-spec.md` proper and gets a dated
entry in `decisions-log.md`; this file just holds it until then.*

## Deferred features (known, from the v1 spec work)

| Feature | Origin | Notes |
|---|---|---|
| Offline mode | Deferred from v1, 2026-08-01 | Read-cached client layer (service worker + IndexedDB) once the v1 API shape has settled. No offline planning — the agent needs the LLM API regardless. |
| Prescribed-text grounding | Deferred from v1, 2026-08-01 | Ground English lesson planning in the actual source text. Blocked on the copyright open question — how much of a text can reasonably reach an LLM API (fair dealing is narrower than commonly assumed, and predates sending full texts to a third-party API). Needs a real answer, possibly a school-policy/licensing check, before scoping. **Candidate approach (added 2026-08-01, from Lodi):** instead of storing full/excerpted texts as an Asset, have the agent search the web on demand rather than persist a copy. Doesn't fully resolve copyright — full legal copies of in-copyright, commercially-published children's books are rarely hosted openly online, so a search turning up "the whole text" is likely a pirated scan, which is arguably worse than working from Jen's own owned copy. More realistic version: agent searches for *secondary* material (study guides, publisher sample chapters, teaching resources) plus relies on training-data familiarity for well-known texts (good for discussing themes/characters, unreliable for exact quotes), while Jen pastes in specific passages from her own copy when a lesson needs an exact quote. Upside: no dedicated text-storage entity or retention question if this path is taken — simplifies the technical design versus the original "store the text" framing. |
| Marking support | Named in product-spec non-goals | Photo of student work → AI-assisted feedback. Largest privacy surface of anything in the roadmap — must use anonymised/pseudonymised student references, never names, per the standing no-child-data-to-LLM principle. |
| Cross-school plan review | Named in product-spec non-goals | Jen's head-of-history duty: reviewing other teachers' history plans. Distinct workflow, not yet scoped. |
| Reporting | Named in product-spec north star | Parent/school progress reports. Next-phase direction alongside marking, not yet scoped. Expected to inherit the same anonymisation constraint. |
| Event/trip record detail | Product-spec §8, intentionally deferred | Fuller trip planning — logistics, cost, risk assessment, parental consent — beyond today's minimal `Event` entity. Explicitly meant to wait until v1's core planning loop is proven in real use before scoping. |
| Calendar sync (Outlook/Google) | Out of scope for v1 | Standalone in-app calendar only for v1. Revisit if the lack of sync turns out to be a real friction point. |
| New-email alerts from Jen's school account | Lodi, 2026-12-11 | In-app alert (and optionally a phone notification) showing sender, subject and time of new mail, with a link to open Outlook. Server polls Microsoft 365 with a read-only, metadata-only mail permission; nothing is passed to Claude and no email content is stored. **Blocked on the school**: their IT must approve connecting the app to her Microsoft 365 mailbox. Reading or acting on email content is out of scope (pupil data would reach the LLM). |

## Feedback intake

Dated entries from Jen's actual usage once v1 is live. Raw notes go here
first; anything that turns into a real scope decision gets triaged up into
the table above (or directly into `product-spec.md` if it's urgent enough
to jump the queue) and logged in `decisions-log.md`.

*(none yet — v1 is still building)*
