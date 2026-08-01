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
 * One actual teaching session. Differentiation and the teaching deck are
 * deliberately not separate entities — they live inline in
 * {@code planContent}/{@code deckContent}. {@code slot} is nullable so a
 * Lesson can exist unscheduled (mid-replan) without losing its content.
 */
@Entity
@Table(name = "lesson")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Lesson {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "topic_id", nullable = false)
	private Topic topic;

	/** Which subject this specific lesson addresses. */
	@Column(nullable = false)
	private String subject;

	@Column(nullable = false)
	private String title;

	/** Short summary, distinct from the full plan. */
	private String description;

	/** Differentiation lives inline here. */
	@Column(columnDefinition = "text")
	private String planContent;

	/** Slides live inline here. */
	@Column(columnDefinition = "text")
	private String deckContent;

	/** Nullable — a lesson can exist unscheduled, mid-replan. */
	@ManyToOne
	@JoinColumn(name = "slot_id")
	private Slot slot;
}
