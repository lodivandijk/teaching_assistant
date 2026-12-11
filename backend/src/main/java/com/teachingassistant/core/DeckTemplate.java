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

/** An uploaded master .pptx. The newest one is the current master for new decks. */
@Entity
@Table(name = "deck_template")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeckTemplate {

	@Id
	private UUID id;

	@Column(nullable = false)
	private String filename;

	@Column(nullable = false, columnDefinition = "bytea")
	private byte[] content;

	@Column(nullable = false)
	private Instant uploadedAt;
}
