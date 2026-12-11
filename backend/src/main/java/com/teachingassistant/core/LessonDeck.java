package com.teachingassistant.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A lesson's built teaching deck (.pptx). The slide outline also lives in
 * {@link Lesson#getDeckContent()} as Markdown, which the viewer shows.
 */
@Entity
@Table(name = "lesson_deck")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LessonDeck {

	@Id
	private UUID lessonId;

	@Column(nullable = false, columnDefinition = "bytea")
	private byte[] pptx;

	@Column(nullable = false)
	private int slideCount;

	@Column(nullable = false)
	private String templateFilename;

	@Column(nullable = false)
	private Instant builtAt;
}
