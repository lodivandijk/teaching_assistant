package com.teachingassistant.core;

/**
 * The recurring category a {@link TemplateSlot} / {@link Slot} belongs to.
 * SPELLING, WHOLE_CLASS_READING, REGISTRATION, WORSHIP, BREAK, LUNCHTIME,
 * and ACCELERATED_READER exist for calendar completeness only — no
 * {@link Lesson} is ever planned against them.
 */
public enum SlotType {
	MATHS,
	ENGLISH,
	SCIENCE,
	PE,
	FRENCH,
	RE,
	COMPUTING,
	ART,
	TOPIC,
	REGISTRATION,
	WORSHIP,
	WHOLE_CLASS_READING,
	SPELLING,
	BREAK,
	LUNCHTIME,
	ACCELERATED_READER
}
