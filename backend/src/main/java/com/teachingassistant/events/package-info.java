/**
 * Events — Tier 2 (parallelizable once {@code core} exists, but has thin
 * dependency edges into {@code curriculum} and {@code timetable} — see
 * below).
 *
 * <p>Owns {@code Event} and {@code EventObjective} (in
 * {@code com.teachingassistant.core}). Responsible for: simple calendar
 * entries (trips, whole-school occasions) outside the normal lesson
 * timetable.
 *
 * <p>Tools this module backs: {@code create_event},
 * {@code link_event_objective}. See docs/technical-spec.md §5.
 *
 * <p>Three thin dependency edges, not full coupling: creating an Event
 * auto-cancels overlapping {@code timetable} Slots for that day and marks
 * that week's {@code timetable} {@code CalendarWeekRender} stale, and
 * {@code link_event_objective} writes into {@code curriculum}'s
 * {@code TopicObjective}. Otherwise self-contained.
 */
package com.teachingassistant.events;
