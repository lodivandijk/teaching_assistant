package com.teachingassistant.core;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The recurring weekly schedule grid. {@link Slot} rows are materialized
 * from this for each academic year, skipping any date inside a
 * {@link Holiday}.
 */
@Entity
@Table(name = "timetable_template")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TimetableTemplate {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false)
	private String label;

	/** Set by the database; the newest template is the current one. */
	@Column(name = "created_at", insertable = false, updatable = false)
	private Instant createdAt;

	@Builder.Default
	@OneToMany(mappedBy = "template", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<TemplateSlot> slots = new ArrayList<>();
}
