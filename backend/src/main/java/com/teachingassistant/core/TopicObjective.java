package com.teachingassistant.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * Links a {@link LearningObjective} into a {@link Topic}. This is the
 * single source of truth for coverage — {@code status} lives here, not on
 * {@link LessonObjective}/{@link EventObjective}, which are plain
 * associations only. See docs/technical-spec.md §3.
 */
@Entity
@Table(name = "topic_objective")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TopicObjective {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "topic_id", nullable = false)
	private Topic topic;

	@ManyToOne(optional = false)
	@JoinColumn(name = "objective_id", nullable = false)
	private LearningObjective objective;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	@Builder.Default
	private ObjectiveStatus status = ObjectiveStatus.PENDING;

	@Column(columnDefinition = "text")
	private String notes;
}
