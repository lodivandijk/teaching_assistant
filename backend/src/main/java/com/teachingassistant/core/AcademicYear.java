package com.teachingassistant.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A school academic year — the root of everything year-scoped in this
 * model (Subject, Topic, Slot generation, Holidays). See
 * docs/technical-spec.md §3.
 */
@Entity
@Table(name = "academic_year")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AcademicYear {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	/** e.g. "2026-27" */
	@Column(nullable = false, unique = true)
	private String label;

	@Column(nullable = false)
	private LocalDate startDate;

	@Column(nullable = false)
	private LocalDate endDate;
}
