package com.teachingassistant.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * What a {@link TemplateSlot} / {@link Slot} is for ("Maths", "Break",
 * "Music"). Data Jen edits through the chat, not a fixed list in code
 * (V3__editable_slot_types.sql). Its {@link SubjectCategory} sets the
 * colour; ROUTINE slots never carry a {@link Lesson}.
 */
@Entity
@Table(name = "slot_type")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SlotType {

	@Id
	private UUID id;

	@Column(nullable = false)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SubjectCategory category;

	public boolean isPlannable() {
		return category != SubjectCategory.ROUTINE;
	}
}
