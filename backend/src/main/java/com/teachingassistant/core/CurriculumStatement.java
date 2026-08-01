package com.teachingassistant.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Reference data — a National Curriculum statement. Global, not
 * year-scoped. {@link LearningObjective} rows may optionally link to one
 * of these for traceability, but don't have to.
 */
@Entity
@Table(name = "curriculum_statement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CurriculumStatement {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false)
	private String subject;

	@Column(nullable = false)
	private String keyStage;

	@Column(nullable = false)
	private String yearGroup;

	@Column(nullable = false, columnDefinition = "text")
	private String statementText;

	private String code;
}
