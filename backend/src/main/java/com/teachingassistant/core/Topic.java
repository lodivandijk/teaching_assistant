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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The actual planning object — not {@link Subject}. A subject like Maths is
 * usually broken into a sequence of narrower, time-boxed Topics ("Maths —
 * Division" for three weeks, then "Maths — Subtraction"). A Topic usually
 * draws objectives from one Subject, but can be cross-cutting (Rainforest
 * pulling in Geography and Art). Carries its own date range rather than
 * belonging to a fixed term, since it can span term boundaries.
 */
@Entity
@Table(name = "topic")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Topic {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "academic_year_id", nullable = false)
	private AcademicYear academicYear;

	/** e.g. "Rainforest", "Maths — Division" */
	@Column(nullable = false)
	private String title;

	@Column(nullable = false)
	private LocalDate startDate;

	@Column(nullable = false)
	private LocalDate endDate;

	/** Short prose description, shown at the top of the rendered topic document. */
	@Column(columnDefinition = "text")
	private String summary;

	/**
	 * Running freeform discussion the agent appends to on request — "note
	 * that for next year", a reflection after teaching a lesson, anything
	 * worth remembering that isn't a structured field. Distinct from
	 * {@link TopicObjective#getNotes()} (scoped to one objective) and from
	 * {@link Lesson#getPlanContent()} (the plan itself). Rendered at the
	 * bottom of the topic's document view.
	 */
	@Column(columnDefinition = "text")
	private String notes;

	@Builder.Default
	@OneToMany(mappedBy = "topic", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<TopicObjective> objectives = new ArrayList<>();

	@Builder.Default
	@OneToMany(mappedBy = "topic", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<Lesson> lessons = new ArrayList<>();

	/** The timetable slots it's taught in, e.g. Science and Topic. Shapes the term view. */
	@Builder.Default
	@jakarta.persistence.ManyToMany
	@jakarta.persistence.JoinTable(
			name = "topic_slot_type",
			joinColumns = @jakarta.persistence.JoinColumn(name = "topic_id"),
			inverseJoinColumns = @jakarta.persistence.JoinColumn(name = "slot_type_id"))
	private java.util.Set<SlotType> slotTypes = new java.util.HashSet<>();
}
