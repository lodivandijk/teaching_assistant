/**
 * Agent orchestration — Tier 3 (sequential; needs the Tier 2 domain
 * modules to exist, since it wraps their services as tools).
 *
 * <p>Owns: the Claude tool-use loop (Anthropic Java SDK, direct — not
 * Spring AI, see docs/technical-spec.md §4), system prompt construction,
 * and conversation/session handling. Exposes {@code timetable},
 * {@code curriculum}, {@code assets}, and {@code events} service methods
 * to the model as tools via {@code BetaToolRunner}.
 *
 * <p>System-prompt guideline (not a tool): explain concepts in plain
 * language whenever Jen seems unsure what something means or how to use
 * it, grounded in her own current data. There is no separate glossary or
 * help UI — this is a behaviour, not a feature. See
 * docs/technical-spec.md §5.
 *
 * <p>The viewer pane has no independent navigation or browsing path of its
 * own — every request, including routine lookups, goes through this
 * module's tool-use loop and comes back as a rendered document via the
 * Rendering tool group ({@code list_topics}, {@code render_topic_detail},
 * {@code render_lesson_detail}, {@code get_week_calendar_image}, etc.,
 * backed by {@code curriculum} and {@code timetable}). Plain REST is used
 * only downstream of that, to serve the raw bytes of a cached calendar
 * image the agent has already decided to show — never as an independent
 * browsing path. See docs/technical-spec.md §1/§5.
 */
package com.teachingassistant.agent;
