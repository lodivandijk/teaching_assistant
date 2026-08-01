/**
 * Timetable & calendar — Tier 2 (parallelizable once {@code core} exists).
 *
 * <p>Owns {@code TimetableTemplate}/{@code TemplateSlot}, {@code Slot}, and
 * {@code Holiday} (all in {@code com.teachingassistant.core}). Responsible
 * for: natural-language schedule setup, materializing {@code Slot} rows for
 * an academic year (skipping Holiday dates), holiday management, and
 * availability queries.
 *
 * <p>Tools this module backs: {@code set_timetable_template},
 * {@code generate_slots_for_year}, {@code add_holiday},
 * {@code reschedule_lesson}, {@code cancel_slot},
 * {@code query_available_slots}. See docs/technical-spec.md §5.
 *
 * <p>Depends only on {@code core}. Does not know about {@code curriculum}'s
 * planning logic — {@code Lesson.slot} is the only coupling point, and it's
 * a single nullable foreign key.
 */
package com.teachingassistant.timetable;
