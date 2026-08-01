/**
 * Curriculum & planning — Tier 2 (parallelizable once {@code core}
 * exists). The largest domain module.
 *
 * <p>Owns {@code Subject}, {@code CurriculumStatement},
 * {@code LearningObjective}, {@code Topic}, {@code TopicObjective},
 * {@code Lesson}, and {@code LessonObjective} (all in
 * {@code com.teachingassistant.core}). Responsible for: topic/objective/
 * lesson planning, coverage tracking, and the replanning primitives used
 * during mid-week deviation conversations (there is no dedicated "replan"
 * operation — see docs/technical-spec.md §3).
 *
 * <p>Tools this module backs: {@code create_topic}, {@code update_topic},
 * {@code create_learning_objective}, {@code add_objective_to_topic},
 * {@code update_objective_status}, {@code create_lesson},
 * {@code update_lesson}, {@code link_lesson_objective},
 * {@code unlink_lesson_objective}, {@code get_topic_coverage},
 * {@code get_subject_coverage}, {@code find_cross_subject_links},
 * {@code get_remaining_capacity}. See docs/technical-spec.md §5.
 *
 * <p>Depends only on {@code core}. Coverage/capacity queries here also need
 * to read {@code timetable}'s {@code Slot} rows (via {@code Lesson.slot}),
 * but that's a read, not a structural dependency on the timetable module's
 * own logic.
 */
package com.teachingassistant.curriculum;
