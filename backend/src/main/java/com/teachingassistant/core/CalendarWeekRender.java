package com.teachingassistant.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A cached, pre-rendered image of one calendar week — the calendar is never
 * computed at request time. {@code get_week_calendar_image} (see
 * docs/technical-spec.md §5) serves {@code image} as-is when {@code stale}
 * is false; when true (or no row exists yet for that week), it regenerates
 * from that week's {@link Slot}/{@link Event} rows, stores the new image,
 * and clears {@code stale}.
 *
 * <p>Any tool that mutates a {@link Slot} or creates/edits an {@link Event}
 * marks the row for that date's week {@code stale = true} — regeneration
 * itself is always lazy, on next request, never triggered eagerly by the
 * write.
 *
 * <p>Stored as Postgres {@code bytea} rather than on disk or in object
 * storage: small enough that a second storage target isn't worth it, and it
 * rides along in the existing {@code pg_dump} backup for free.
 */
@Entity
@Table(
		name = "calendar_week_render",
		uniqueConstraints = @UniqueConstraint(columnNames = {"academic_year_id", "week_start"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalendarWeekRender {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "academic_year_id", nullable = false)
	private AcademicYear academicYear;

	/** Monday of the rendered week. */
	@Column(name = "week_start", nullable = false)
	private LocalDate weekStart;

	/** PNG bytes. */
	@Column(nullable = false, columnDefinition = "bytea")
	private byte[] image;

	@Column(nullable = false)
	private Instant renderedAt;

	/** Set true by any Slot/Event mutation touching this week. */
	@Column(nullable = false)
	@Builder.Default
	private boolean stale = true;
}
