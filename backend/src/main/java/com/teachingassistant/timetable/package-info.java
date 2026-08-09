/**
 * Timetable & calendar — Tier 2 (parallelizable once {@code core} exists).
 *
 * <p>Owns {@code TimetableTemplate}/{@code TemplateSlot}, {@code Slot},
 * {@code Holiday}, and {@code CalendarWeekRender} (all in
 * {@code com.teachingassistant.core}). Responsible for: natural-language
 * schedule setup, materializing {@code Slot} rows for an academic year
 * (skipping Holiday dates), holiday management, availability queries, and
 * the cached weekly calendar image — never computed live, regenerated
 * lazily on next request once marked stale (see
 * {@code CalendarWeekRender}'s javadoc and docs/technical-spec.md §3).
 *
 * <p>Tools this module backs: {@code set_timetable_template},
 * {@code generate_slots_for_year}, {@code add_holiday},
 * {@code reschedule_lesson}, {@code cancel_slot},
 * {@code query_available_slots}. Implemented so far (prototype slice, see
 * docs/prototype-checklist.md): the first three, plus
 * {@code render_week_calendar} — a live markdown/HTML render straight from
 * that week's {@code Slot} rows, standing in for
 * {@code get_week_calendar_image}/{@code CalendarWeekRender} until the
 * PNG-caching version is built (deliberately deferred past the prototype).
 * Once that lands, any write here touching a Slot must mark the affected
 * week's {@code CalendarWeekRender} stale. See docs/technical-spec.md §5.
 *
 * <p>Depends only on {@code core}. Does not know about {@code curriculum}'s
 * planning logic — {@code Lesson.slot} is the only coupling point, and it's
 * a single nullable foreign key.
 */
package com.teachingassistant.timetable;
