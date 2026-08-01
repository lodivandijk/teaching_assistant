package com.teachingassistant.core;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A subject's curriculum scope for one academic year — re-created each
 * year (seeded from {@link CurriculumStatement} reference data where
 * possible, then freely edited), not an evergreen entity. This is what
 * keeps year-over-year cloning simple: clone the whole Subject record.
 */
@Entity
@Table(name = "subject")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Subject {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "academic_year_id", nullable = false)
	private AcademicYear academicYear;

	/** e.g. "Maths" */
	@Column(nullable = false)
	private String name;

	/** Scope/notes for this subject this year. */
	@Column(columnDefinition = "text")
	private String description;

	@Builder.Default
	@OneToMany(mappedBy = "subject", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<LearningObjective> objectives = new ArrayList<>();
}
