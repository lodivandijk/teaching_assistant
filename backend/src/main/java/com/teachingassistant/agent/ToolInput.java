package com.teachingassistant.agent;

import com.anthropic.core.JsonValue;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

/** Ergonomic read access over a tool_use block's raw JSON input. */
final class ToolInput {

	private final Map<String, JsonValue> raw;

	@SuppressWarnings("unchecked")
	private ToolInput(JsonValue input) {
		// A tool called with no arguments arrives with its input missing.
		this.raw = (Map<String, JsonValue>) input.asObject().orElse(Map.of());
	}

	static ToolInput of(JsonValue input) {
		return new ToolInput(input);
	}

	String requireString(String key) {
		JsonValue value = raw.get(key);
		if (value == null) {
			throw new IllegalArgumentException("Missing required field: " + key);
		}
		return value.asStringOrThrow();
	}

	String optString(String key) {
		JsonValue value = raw.get(key);
		return value == null ? null : value.asStringOrThrow();
	}

	UUID requireUuid(String key) {
		return UUID.fromString(requireString(key));
	}

	UUID optUuid(String key) {
		String value = optString(key);
		return value == null ? null : UUID.fromString(value);
	}

	LocalDate requireDate(String key) {
		return LocalDate.parse(requireString(key));
	}

	LocalDate optDate(String key) {
		String value = optString(key);
		return value == null ? null : LocalDate.parse(value);
	}

	LocalTime optTime(String key) {
		String value = optString(key);
		return value == null ? null : LocalTime.parse(value);
	}

	boolean optBoolean(String key) {
		JsonValue value = raw.get(key);
		return value != null && Boolean.TRUE.equals(value.asBoolean().orElse(null));
	}

	/** A list of strings, or null when the field is absent. */
	java.util.List<String> optStringList(String key) {
		JsonValue value = raw.get(key);
		if (value == null) {
			return null;
		}
		@SuppressWarnings("unchecked")
		java.util.List<JsonValue> items = (java.util.List<JsonValue>) value.asArray().orElse(null);
		if (items == null) {
			throw new IllegalArgumentException(key + " must be a list");
		}
		return items.stream()
				.map(JsonValue::asStringOrThrow)
				.toList();
	}

	/** Raw access for fields needing custom parsing (e.g. arrays) beyond the typed helpers above. */
	JsonValue rawField(String key) {
		return raw.get(key);
	}
}
