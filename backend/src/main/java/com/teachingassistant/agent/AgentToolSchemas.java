package com.teachingassistant.agent;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool definitions (JSON schemas) for the manual tool-use loop in
 * {@link AgentChatService}. Names and behaviour match the "Planning" and
 * "Rendering" tool groups in docs/technical-spec.md §5 — the prototype
 * slice only (no timetable/events/assets/delivery tools yet).
 */
final class AgentToolSchemas {

	private AgentToolSchemas() {}

	static List<Tool> all() {
		return List.of(
				tool(
						"set_timetable_template",
						"Set up (or replace) the recurring weekly timetable grid from a natural-language"
								+ " description of Jen's schedule. Each entry is one recurring slot.",
						props(
								"label", stringProp("Short label for this template, e.g. \"2026-27 timetable\"."),
								"slots", arrayOfObjects(
										"One entry per recurring slot in the week.",
										Map.of(
												"dayOfWeek", enumProp(
														"Day of the week.",
														List.of(
																"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY",
																"SATURDAY", "SUNDAY")),
												"startTime", stringProp("Start time, 24h HH:MM, e.g. \"09:00\"."),
												"endTime", stringProp("End time, 24h HH:MM, e.g. \"10:00\"."),
												"slotType", enumProp(
														"What this slot is for.",
														List.of(
																"MATHS", "ENGLISH", "SCIENCE", "PE", "FRENCH", "RE",
																"COMPUTING", "ART", "TOPIC", "REGISTRATION", "WORSHIP",
																"WHOLE_CLASS_READING", "SPELLING", "BREAK", "LUNCHTIME",
																"ACCELERATED_READER"))),
										List.of("dayOfWeek", "startTime", "endTime", "slotType"))),
						List.of("label", "slots")),
				tool(
						"generate_slots_for_year",
						"Materialize dated Slot rows for an academic year from a timetable template,"
								+ " skipping any dates inside a Holiday. Run this once the template and any"
								+ " holidays for the year are set up.",
						props(
								"academicYearId", uuidProp("The year to generate slots for."),
								"templateId", uuidProp("The timetable template to generate from.")),
						List.of("academicYearId", "templateId")),
				tool(
						"add_holiday",
						"Block out a date range on the calendar (half-term, INSET day, etc.) — no slots"
								+ " get generated for dates inside it.",
						props(
								"academicYearId", uuidProp("The academic year this holiday falls in."),
								"label", stringProp("e.g. \"October half term\"."),
								"startDate", dateProp("First day of the holiday."),
								"endDate", dateProp("Last day of the holiday.")),
						List.of("academicYearId", "label", "startDate", "endDate")),
				tool(
						"render_week_calendar",
						"Render the calendar for one week as a table, live from that week's Slots. This"
								+ " is what the viewer pane shows when Jen asks something like \"show me this"
								+ " week's calendar\". (Prototype: HTML/markdown table, not the cached image"
								+ " version described elsewhere in the spec.)",
						props("weekStart", dateProp("The Monday of the week to render.")),
						List.of("weekStart")),
				tool(
						"create_academic_year",
						"Create a new academic year. Only needed if none exists yet, or Jen"
								+ " explicitly wants to set up a new/future year.",
						props(
								"label", stringProp("Short label, e.g. \"2026-27\"."),
								"startDate", dateProp("First day of the academic year."),
								"endDate", dateProp("Last day of the academic year.")),
						List.of("label", "startDate", "endDate")),
				tool(
						"get_current_academic_year",
						"Look up the id/label/dates of the most recently created academic year, if"
								+ " one exists. Use this to discover an existing year's id before calling"
								+ " generate_slots_for_year or add_holiday, which need it explicitly (unlike"
								+ " create_subject/create_topic, which default to the current year on their"
								+ " own).",
						props(),
						List.of()),
				tool(
						"create_subject",
						"Create a subject's curriculum scope for an academic year (e.g. \"Maths\","
								+ " \"Geography\"). This is the container learning objectives live"
								+ " under.",
						props(
								"academicYearId", uuidProp("Optional. Defaults to the most recent academic year."),
								"name", stringProp("Subject name, e.g. \"Maths\"."),
								"description", stringProp("Optional scope/notes for this subject this year.")),
						List.of("name")),
				tool(
						"create_topic",
						"Create a topic — the actual planning object. Usually single-subject and"
								+ " time-boxed (e.g. \"Maths — Division\" for three weeks), sometimes"
								+ " cross-cutting (e.g. \"Rainforest\" pulling in Geography and Art).",
						props(
								"academicYearId", uuidProp("Optional. Defaults to the most recent academic year."),
								"title", stringProp("e.g. \"Rainforest\", \"Maths — Division\"."),
								"startDate", dateProp("Start of this topic's window."),
								"endDate", dateProp("End of this topic's window."),
								"summary", stringProp("Optional short prose description.")),
						List.of("title", "startDate", "endDate")),
				tool(
						"update_topic",
						"Update a topic's title, date range, or summary. Omit fields that shouldn't"
								+ " change.",
						props(
								"topicId", uuidProp("The topic to update."),
								"title", stringProp("Optional new title."),
								"startDate", dateProp("Optional new start date."),
								"endDate", dateProp("Optional new end date."),
								"summary", stringProp("Optional new summary.")),
						List.of("topicId")),
				tool(
						"update_topic_notes",
						"Append a freeform note to a topic's running discussion log — for anything"
								+ " worth remembering that isn't a structured field (a reflection after"
								+ " teaching, an idea for next year).",
						props(
								"topicId", uuidProp("The topic to append a note to."),
								"note", stringProp("The note text to append.")),
						List.of("topicId", "note")),
				tool(
						"create_learning_objective",
						"Add a learning objective to a subject's year bank. This is the objective's"
								+ " home; add_objective_to_topic pulls it into a specific topic afterward.",
						props(
								"subjectId", uuidProp("The subject this objective belongs to."),
								"description", stringProp("The objective, in Jen's own wording.")),
						List.of("subjectId", "description")),
				tool(
						"add_objective_to_topic",
						"Pull an existing learning objective into a topic, making it part of that"
								+ " topic's coverage tracking. Returns a topicObjectiveId — use that (not"
								+ " the objectiveId) for update_objective_status and link_lesson_objective.",
						props(
								"topicId", uuidProp("The topic."),
								"objectiveId", uuidProp("The learning objective (from create_learning_objective).")),
						List.of("topicId", "objectiveId")),
				tool(
						"update_objective_status",
						"Update whether a topic's objective has been covered.",
						props(
								"topicObjectiveId", uuidProp("From add_objective_to_topic's result."),
								"status", enumProp(
										"New status.",
										List.of("PENDING", "DELIVERED", "PARTIALLY_DELIVERED", "SKIPPED")),
								"notes", stringProp("Optional notes on the status change.")),
						List.of("topicObjectiveId", "status")),
				tool(
						"create_lesson",
						"Create one actual teaching session under a topic. Differentiation for all"
								+ " ability tiers belongs inline in planContent as prose — there are no"
								+ " separate per-tier fields.",
						props(
								"topicId", uuidProp("The topic this lesson belongs to."),
								"subject", stringProp("Which subject this specific lesson addresses."),
								"title", stringProp("Lesson title."),
								"description", stringProp("Optional short summary."),
								"planContent", stringProp(
										"The lesson plan, including differentiation for all ability tiers"
												+ " written inline as prose."),
								"deckContent", stringProp("Optional teaching deck content (slides), as markdown.")),
						List.of("topicId", "subject", "title")),
				tool(
						"update_lesson",
						"Update a lesson's title, description, plan, or deck. Omit fields that"
								+ " shouldn't change.",
						props(
								"lessonId", uuidProp("The lesson to update."),
								"title", stringProp("Optional new title."),
								"description", stringProp("Optional new short summary."),
								"planContent", stringProp("Optional new plan content."),
								"deckContent", stringProp("Optional new deck content.")),
						List.of("lessonId")),
				tool(
						"link_lesson_objective",
						"Record that a specific lesson is (one of the ways) delivering a topic"
								+ " objective. A lesson can link to several objectives; an objective can"
								+ " be linked from several lessons (e.g. after being redistributed"
								+ " following a cancellation).",
						props(
								"lessonId", uuidProp("The lesson."),
								"topicObjectiveId", uuidProp("From add_objective_to_topic's result.")),
						List.of("lessonId", "topicObjectiveId")),
				tool(
						"list_topics",
						"Render the topics-overview document: every topic with its lesson count and"
												+ " delivered/pending objective split. This is what the viewer pane"
												+ " shows when Jen asks something like \"what topics do I have"
												+ " planned\".",
						props("academicYearId", uuidProp("Optional. Defaults to all years.")),
						List.of()),
				tool(
						"render_topic_detail",
						"Render one topic's full document: summary, objectives with status, lessons,"
								+ " and any notes. This is what the viewer pane shows for a specific topic.",
						props("topicId", uuidProp("The topic to render.")),
						List.of("topicId")),
				tool(
						"render_lesson_detail",
						"Render a lesson's full document: plan (with inline differentiation) and its"
								+ " deck linked underneath. This is what the viewer pane shows for a"
								+ " specific lesson.",
						props("lessonId", uuidProp("The lesson to render.")),
						List.of("lessonId")));
	}

	private static Tool tool(
			String name, String description, Map<String, Object> properties, List<String> required) {
		Tool.InputSchema.Properties.Builder propsBuilder = Tool.InputSchema.Properties.builder();
		properties.forEach((key, schema) -> propsBuilder.putAdditionalProperty(key, JsonValue.from(schema)));
		return Tool.builder()
				.name(name)
				.description(description)
				.inputSchema(Tool.InputSchema.builder()
						.properties(propsBuilder.build())
						.required(required)
						.build())
				.build();
	}

	/** Ordered varargs helper: propKey1, schema1, propKey2, schema2, ... */
	private static Map<String, Object> props(Object... keyValuePairs) {
		Map<String, Object> map = new LinkedHashMap<>();
		for (int i = 0; i < keyValuePairs.length; i += 2) {
			map.put((String) keyValuePairs[i], keyValuePairs[i + 1]);
		}
		return map;
	}

	private static Map<String, Object> stringProp(String description) {
		return Map.of("type", "string", "description", description);
	}

	private static Map<String, Object> uuidProp(String description) {
		return Map.of("type", "string", "description", description + " A UUID returned by an earlier tool call.");
	}

	private static Map<String, Object> dateProp(String description) {
		return Map.of("type", "string", "format", "date", "description", description + " ISO-8601 (YYYY-MM-DD).");
	}

	private static Map<String, Object> enumProp(String description, List<String> values) {
		return Map.of("type", "string", "description", description, "enum", values);
	}

	private static Map<String, Object> arrayOfObjects(
			String description, Map<String, Object> itemProperties, List<String> itemRequired) {
		return Map.of(
				"type", "array",
				"description", description,
				"items", Map.of(
						"type", "object",
						"properties", itemProperties,
						"required", itemRequired));
	}
}
