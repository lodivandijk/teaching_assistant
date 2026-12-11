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
						"list_slot_types",
						"List the slot types (Maths, Topic, Break, ...) and their colour category.",
						props(),
						List.of()),
				tool(
						"add_slot_type",
						"Add a new slot type Jen wants on her timetable, e.g. Music or History.",
						props(
								"name", stringProp("e.g. \"Music\"."),
								"category", enumProp("Colour category. ROUTINE slots never hold lessons.",
										List.of("CORE", "TOPIC", "SPECIALS", "ROUTINE"))),
						List.of("name", "category")),
				tool(
						"update_slot_type",
						"Rename a slot type and/or change its category. Every slot of that type follows.",
						props(
								"name", stringProp("Current name."),
								"newName", stringProp("Optional new name."),
								"category", enumProp("Optional new category.", List.of("CORE", "TOPIC", "SPECIALS", "ROUTINE"))),
						List.of("name")),
				tool(
						"get_timetable_template",
						"Look up the current weekly timetable template: its id and every recurring slot.",
						props(),
						List.of()),
				tool(
						"schedule_lesson",
						"Put a saved lesson into a slot on the calendar. Identify the slot by slotId, or by"
								+ " date and startTime.",
						withLesson(SLOT_REF),
						List.of("lessonId")),
				tool(
						"reschedule_lesson",
						"Move a scheduled lesson to a different slot.",
						withLesson(SLOT_REF),
						List.of("lessonId")),
				tool(
						"unschedule_lesson",
						"Take a lesson off the calendar without deleting it.",
						props("lessonId", uuidProp("The lesson.")),
						List.of("lessonId")),
				tool(
						"cancel_slot",
						"Cancel one slot (e.g. a lesson lost to an assembly). A lesson in it becomes"
								+ " unscheduled; then help Jen replan its objectives.",
						SLOT_REF,
						List.of()),
				tool(
						"create_event",
						"Add a one-off event to the calendar: a trip, non-uniform day, assembly, parents'"
								+ " evening, sports day, show. Not for holidays or INSET days (add_holiday).",
						EVENT_FIELDS,
						List.of("title", "date")),
				tool(
						"update_event",
						"Change an event. Only the fields given change.",
						withEvent(EVENT_FIELDS),
						List.of("eventId")),
				tool(
						"delete_event",
						"Remove an event from the calendar.",
						props("eventId", uuidProp("The event.")),
						List.of("eventId")),
				tool(
						"list_events",
						"Events (trips, special days and so on) between two dates, with their notes for parents.",
						props("from", dateProp("First date."), "to", dateProp("Last date.")),
						List.of("from", "to")),
				tool(
						"query_available_slots",
						"Free slots (no lesson, not cancelled, not routine) in a date range, optionally"
								+ " of one slot type.",
						props(
								"slotType", stringProp("Optional slot type name, e.g. \"Science\"."),
								"from", dateProp("First date."),
								"to", dateProp("Last date.")),
						List.of("from", "to")),
				tool(
						"get_remaining_capacity",
						"Per slot type in a date range: total slots, how many hold a lesson, how many are"
								+ " free or cancelled. Use it to check a plan fits before committing to it.",
						props(
								"slotType", stringProp("Optional slot type name."),
								"from", dateProp("First date."),
								"to", dateProp("Last date.")),
						List.of("from", "to")),
				tool(
						"create_lesson_deck",
						"Build (or rebuild) a saved lesson's teaching deck as a PowerPoint file from Jen's"
								+ " current master template. A title slide is added automatically from the"
								+ " lesson; give the content slides here.",
						props(
								"lessonId", uuidProp("The lesson."),
								"slides", arrayOfObjects(
										"Content slides in order.",
										Map.of(
												"title", stringProp("Slide title, short."),
												"bullets", Map.of(
														"type", "array",
														"items", Map.of("type", "string"),
														"description", "On-slide lines the children read: few and short."),
												"notes", stringProp("Speaker notes for Jen: what to say or do.")),
										List.of("title"))),
						List.of("lessonId", "slides")),
				tool(
						"get_topic_objectives",
						"A topic's objectives (with topicObjectiveId, status and the lessons covering each)"
								+ " and its lessons (with lessonId and when scheduled). Use it to get the ids"
								+ " needed for link_lesson_objective, update_objective_status and scheduling,"
								+ " especially for topics created in an earlier chat.",
						props("topicId", uuidProp("The topic.")),
						List.of("topicId")),
				tool(
						"unlink_lesson_objective",
						"Remove an objective from a lesson, e.g. when moving it to another lesson.",
						props(
								"lessonId", uuidProp("The lesson."),
								"topicObjectiveId", uuidProp("The topic objective.")),
						List.of("lessonId", "topicObjectiveId")),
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
												"slotType", stringProp("Name of an existing slot type (see list_slot_types), e.g. \"Maths\".")),
										List.of("dayOfWeek", "startTime", "endTime", "slotType"))),
						List.of("label", "slots")),
				tool(
						"generate_slots_for_year",
						"Build the year's dated slots from a timetable template, skipping holidays. Safe"
								+ " to run again: unused slots in the range are replaced, slots holding a"
								+ " lesson are kept. To apply a timetable change part-way through the year,"
								+ " set the new template then call this with fromDate.",
						props(
								"academicYearId", uuidProp("The year to generate slots for."),
								"templateId", uuidProp("The timetable template to generate from."),
								"fromDate", dateProp("Optional. Rebuild from this date onwards; defaults to the year's start.")),
						List.of("academicYearId", "templateId")),
				tool(
						"add_holiday",
						"Block out a date range on the calendar (half term, INSET day, etc.). Slots"
								+ " already generated inside it are removed, and any lessons in them become"
								+ " unscheduled (the result lists them; offer to reschedule).",
						props(
								"academicYearId", uuidProp("The academic year this holiday falls in."),
								"label", stringProp("e.g. \"October half term\"."),
								"startDate", dateProp("First day of the holiday."),
								"endDate", dateProp("Last day of the holiday.")),
						List.of("academicYearId", "label", "startDate", "endDate")),
				tool(
						"render_week_calendar",
						"Render one week's calendar grid: slots coloured by category, scheduled"
								+ " lessons by subject and title, holidays by name. This is what the viewer"
								+ " pane shows when Jen asks to see a week.",
						props("weekStart", dateProp("Any date in the week to render.")),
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
								"summary", stringProp("Optional short prose description."),
								"slotTypes", Map.of("type", "array", "items", Map.of("type", "string"),
										"description", "Optional. The timetable slot types it's taught in, e.g."
												+ " [\"Science\", \"Topic\"]. Ask Jen when creating a topic.")),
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
								"summary", stringProp("Optional new summary."),
								"slotTypes", Map.of("type", "array", "items", Map.of("type", "string"),
										"description", "Optional. Replaces the whole list. The timetable slot types it's taught in, e.g."
												+ " [\"Science\", \"Topic\"].")),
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
						"render_term_view",
						"Render a half term at a glance: weeks down the side, the lesson slots of the"
								+ " topics running then, each marked written, outline only (title, no plan),"
								+ " free, cancelled or holiday, plus objectives no lesson covers yet. Use for"
								+ " \"show me this half term\" and when planning a topic's lessons.",
						props(
								"date", dateProp("Any date in the half term. The half term's ends come from the saved holidays."),
								"from", dateProp("Optional. Override the start."),
								"to", dateProp("Optional. Override the end."),
								"allSlots", Map.of("type", "boolean", "description",
										"Optional. Show every lesson slot (Maths, English too), not just the topics' own."),
								"slotTypes", Map.of("type", "array", "items", Map.of("type", "string"), "description",
										"Optional. Show only these slot types, e.g. [\"Maths\"] when Jen asks for just"
												+ " the Maths slots. Overrides allSlots and the topics' own.")),
						List.of("date")),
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

	private static final Map<String, Object> SLOT_REF = props(
								"slotId", uuidProp("Optional. The slot, from query_available_slots."),
								"date", dateProp("Optional, with startTime, instead of slotId."),
								"startTime", stringProp("Optional, with date: the slot's start, 24h HH:MM."));

	private static final Map<String, Object> EVENT_FIELDS = props(
			"title", stringProp("Short name, e.g. \"Trip to the Natural History Museum\"."),
			"date", dateProp("The day."),
			"startTime", stringProp("Optional, 24h HH:MM. Leave out for all-day events."),
			"endTime", stringProp("Optional, 24h HH:MM."),
			"notes", stringProp("Optional. What parents need to know (what to bring or wear, costs,"
					+ " forms, collection times), as Jen gave it: don't add details she didn't give."
					+ " Never anything about individual children."));

	private static Map<String, Object> withEvent(Map<String, Object> fields) {
		Map<String, Object> map = props("eventId", uuidProp("The event."));
		map.putAll(fields);
		return map;
	}

	private static Map<String, Object> withLesson(Map<String, Object> slotRef) {
		Map<String, Object> map = props("lessonId", uuidProp("The lesson."));
		map.putAll(slotRef);
		return map;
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
