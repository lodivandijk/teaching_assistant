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
 * <p>The viewer pane does <b>not</b> go through this module — it reads the
 * same domain services directly via plain REST endpoints. See
 * docs/technical-spec.md §1.
 */
package com.teachingassistant.agent;
