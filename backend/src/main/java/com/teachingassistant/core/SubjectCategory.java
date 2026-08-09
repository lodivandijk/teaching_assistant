package com.teachingassistant.core;

/**
 * The four colour categories used consistently across every rendered
 * document — the weekly calendar grid ({@code timetable}) and objective
 * subject chips ({@code curriculum}) — so colour meaning stays the same
 * everywhere rather than each render inventing its own scheme. See
 * decisions-log.md 2026-08-09 "Chat + viewer shell visual style confirmed".
 */
public enum SubjectCategory {
	CORE("Core", "#cfe2ff"),
	TOPIC("Topic", "#e5d4fb"),
	SPECIALS("Specials", "#d1f7dd"),
	ROUTINE("Routine / admin", "#e9ecef");

	public final String label;
	public final String color;

	SubjectCategory(String label, String color) {
		this.label = label;
		this.color = color;
	}

	public static SubjectCategory fromSlotType(SlotType slotType) {
		return switch (slotType) {
			case MATHS, ENGLISH, SCIENCE -> CORE;
			case TOPIC -> TOPIC;
			case PE, FRENCH, RE, COMPUTING, ART -> SPECIALS;
			case REGISTRATION, WORSHIP, WHOLE_CLASS_READING, SPELLING, BREAK, LUNCHTIME, ACCELERATED_READER ->
					ROUTINE;
		};
	}

	/**
	 * Subjects are Jen's own free-text names (see {@link Subject}), not
	 * constrained to {@link SlotType}'s enum — so this matches by name for
	 * the handful of fixed categories and falls back to {@code TOPIC} for
	 * anything else (Geography, History, etc.), since cross-cutting subjects
	 * are most often taught in Topic-type slots rather than having one of
	 * their own.
	 */
	public static SubjectCategory fromSubjectName(String name) {
		if (name == null) {
			return ROUTINE;
		}
		String normalized = name.trim().toLowerCase();
		return switch (normalized) {
			case "maths", "math", "mathematics", "english", "science" -> CORE;
			case "topic" -> TOPIC;
			case "pe", "physical education", "french", "re", "religious education", "computing", "ict", "art" ->
					SPECIALS;
			default -> TOPIC;
		};
	}
}
