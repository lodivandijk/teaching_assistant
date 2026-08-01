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
 * Something uploaded or generated for a lesson — a worksheet, a text, a
 * link. No direct link to {@link Topic} or {@link Subject}: "show me the
 * maths resources" resolves by joining through {@code lesson.subject} /
 * {@code lesson.topic}. {@code lesson} is nullable because Jen may drop a
 * file in before deciding which lesson it belongs to — {@code description}
 * (auto-generated from the context it was added in) is what makes it
 * findable in that case.
 */
@Entity
@Table(name = "asset")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Asset {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false)
	private String title;

	/** Text/markdown, or a file reference. */
	@Column(columnDefinition = "text")
	private String content;

	/** Auto-generated context, for search when unlinked from a lesson. */
	@Column(columnDefinition = "text")
	private String description;

	/** Nullable — may be added before Jen decides which lesson it belongs to. */
	@ManyToOne
	@JoinColumn(name = "lesson_id")
	private Lesson lesson;
}
