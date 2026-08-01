package com.teachingassistant.core;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Plain association: "this Lesson is how we're covering that objective."
 * No status of its own — {@link TopicObjective#getStatus()} is the single
 * source of truth. Many-to-many by design: one Lesson can address several
 * objectives, and one objective can need several Lessons.
 */
@Entity
@Table(name = "lesson_objective")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LessonObjective {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "topic_objective_id", nullable = false)
	private TopicObjective topicObjective;

	@ManyToOne(optional = false)
	@JoinColumn(name = "lesson_id", nullable = false)
	private Lesson lesson;
}
