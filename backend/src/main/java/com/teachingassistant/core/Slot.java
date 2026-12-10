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
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A dated, concrete time box on the calendar. Materialized from
 * {@link TemplateSlot} for the year (skipping {@link Holiday} dates) — this
 * is the source of truth for capacity queries, not a recurrence rule
 * computed at query time. See docs/technical-spec.md §3.
 */
@Entity
@Table(name = "slot")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Slot {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false)
	private LocalDate date;

	@Column(nullable = false)
	private LocalTime startTime;

	@Column(nullable = false)
	private LocalTime endTime;

	@ManyToOne(optional = false)
	@JoinColumn(name = "slot_type_id", nullable = false)
	private SlotType slotType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SlotStatus status;

	/** Nullable — manually added slots (ad hoc extra sessions) have none. */
	@ManyToOne
	@JoinColumn(name = "generated_from_template_slot_id")
	private TemplateSlot generatedFrom;
}
