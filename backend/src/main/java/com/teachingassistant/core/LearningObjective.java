package com.teachingassistant.core;

import jakarta.persistence.Column;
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
 * One learning objective in a {@link Subject}'s year bank. Jen's own
 * wording — may optionally be linked to a {@link CurriculumStatement} for
 * traceability, but custom, non-NC objectives are equally valid.
 */
@Entity
@Table(name = "learning_objective")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LearningObjective {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "subject_id", nullable = false)
	private Subject subject;

	@Column(nullable = false, columnDefinition = "text")
	private String description;

	/** Nullable — not every objective maps to a National Curriculum statement. */
	@ManyToOne
	@JoinColumn(name = "curriculum_statement_id")
	private CurriculumStatement curriculumStatement;
}
