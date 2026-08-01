package com.teachingassistant.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
 * Anything outside the normal lesson timetable — a trip, Sports Day, the
 * Christmas play. Deliberately simple: a calendar entry with notes, kept
 * outside the {@link Slot}/timetable system entirely. Creating an Event
 * auto-cancels any overlapping Slots for that day.
 */
@Entity
@Table(name = "event")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Event {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false)
	private String title;

	@Column(nullable = false)
	private LocalDate date;

	/** Nullable — trips are often all-day. */
	private LocalTime startTime;

	private LocalTime endTime;

	@Column(columnDefinition = "text")
	private String notes;
}
