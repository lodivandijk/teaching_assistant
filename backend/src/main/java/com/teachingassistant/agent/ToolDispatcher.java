package com.teachingassistant.agent;

import com.anthropic.core.JsonValue;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.Event;
import com.teachingassistant.core.LearningObjective;
import com.teachingassistant.core.Lesson;
import com.teachingassistant.core.LessonDeck;
import com.teachingassistant.core.LessonObjective;
import com.teachingassistant.core.ObjectiveStatus;
import com.teachingassistant.core.Holiday;
import com.teachingassistant.core.Slot;
import com.teachingassistant.core.SlotType;
import com.teachingassistant.core.SubjectCategory;
import com.teachingassistant.core.TemplateSlot;
import com.teachingassistant.core.Subject;
import com.teachingassistant.core.TimetableTemplate;
import com.teachingassistant.core.Topic;
import com.teachingassistant.core.TopicObjective;
import com.teachingassistant.curriculum.CurriculumService;
import com.teachingassistant.delivery.DeckService;
import com.teachingassistant.events.EventService;
import com.teachingassistant.timetable.TimetableService;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dispatches a named tool call (from a {@code tool_use} block) to the
 * relevant Tier 2 service and formats the result as the string a
 * {@code tool_result} block carries back to Claude. Planning tools return
 * compact JSON (so Claude can thread returned ids into later calls);
 * Rendering tools return the markdown document itself — see
 * docs/technical-spec.md §5.
 */
@Component
@RequiredArgsConstructor
class ToolDispatcher {

	private final CurriculumService curriculumService;
	private final TimetableService timetableService;
	private final DeckService deckService;
	private final EventService eventService;
	private final ObjectMapper objectMapper;

	/**
	 * @return the tool_result content, or throws — the caller marks the result is_error.
	 * One transaction per tool call, so results can read related data (a
	 * topic's objectives, a lesson's slot) and a failed call changes nothing.
	 */
	@Transactional
	String dispatch(String toolName, JsonValue rawInput) {
		ToolInput in = ToolInput.of(rawInput);

		return switch (toolName) {
			case "set_timetable_template" -> {
				TimetableTemplate template = timetableService.setTimetableTemplate(
						in.requireString("label"), parseTemplateSlots(in.rawField("slots")));
				yield json(Map.of(
						"id", template.getId().toString(),
						"label", template.getLabel(),
						"slotCount", String.valueOf(template.getSlots().size())));
			}
			case "generate_slots_for_year" -> {
				TimetableService.GenerationResult result = timetableService.generateSlotsForYear(
						in.requireUuid("academicYearId"), in.requireUuid("templateId"), in.optDate("fromDate"));
				yield json(Map.of(
						"slotsCreated", String.valueOf(result.created()),
						"unusedSlotsReplaced", String.valueOf(result.removed()),
						"slotsKeptBecauseTheyHoldLessons", String.valueOf(result.keptWithLessons())));
			}
			case "add_holiday" -> {
				TimetableService.HolidayResult result = timetableService.addHoliday(
						in.requireUuid("academicYearId"),
						in.requireString("label"),
						in.requireDate("startDate"),
						in.requireDate("endDate"));
				yield json(Map.of(
						"id", result.holiday().getId().toString(),
						"label", result.holiday().getLabel(),
						"slotsRemoved", String.valueOf(result.slotsRemoved()),
						"lessonsNowUnscheduled", result.displacedLessons().stream()
								.map(l -> l.getTitle() + " (id " + l.getId() + ")")
								.collect(Collectors.joining("; "))));
			}
			case "list_slot_types" -> json(timetableService.listSlotTypes().stream()
					.map(t -> Map.of("name", t.getName(), "category", t.getCategory().name()))
					.toList());
			case "add_slot_type" -> {
				SlotType type = timetableService.addSlotType(
						in.requireString("name"), SubjectCategory.valueOf(in.requireString("category")));
				yield json(Map.of("name", type.getName(), "category", type.getCategory().name()));
			}
			case "update_slot_type" -> {
				String category = in.optString("category");
				SlotType type = timetableService.updateSlotType(
						in.requireString("name"),
						in.optString("newName"),
						category == null ? null : SubjectCategory.valueOf(category));
				yield json(Map.of("name", type.getName(), "category", type.getCategory().name()));
			}
			case "get_timetable_template" -> {
				TimetableTemplate template = timetableService.getCurrentTemplate();
				yield template == null
						? json(Map.of("exists", "false"))
						: json(Map.of(
								"id", template.getId(),
								"label", template.getLabel(),
								"slots", template.getSlots().stream()
										.sorted(Comparator.comparing(TemplateSlot::getDayOfWeek)
												.thenComparing(TemplateSlot::getStartTime))
										.map(t -> t.getDayOfWeek() + " " + t.getStartTime() + "-" + t.getEndTime()
												+ " " + t.getSlotType().getName())
										.toList()));
			}
			case "schedule_lesson" -> {
				Slot slot = timetableService.resolveSlot(in.optUuid("slotId"), in.optDate("date"), in.optTime("startTime"));
				Lesson lesson = timetableService.scheduleLesson(in.requireUuid("lessonId"), slot);
				yield json(Map.of("lesson", lesson.getTitle(), "scheduledFor", describe(slot)));
			}
			case "reschedule_lesson" -> {
				Slot slot = timetableService.resolveSlot(in.optUuid("slotId"), in.optDate("date"), in.optTime("startTime"));
				Lesson lesson = timetableService.scheduleLesson(in.requireUuid("lessonId"), slot);
				yield json(Map.of("lesson", lesson.getTitle(), "movedTo", describe(slot)));
			}
			case "unschedule_lesson" -> {
				Lesson lesson = timetableService.unscheduleLesson(in.requireUuid("lessonId"));
				yield json(Map.of("lesson", lesson.getTitle(), "scheduled", "false"));
			}
			case "cancel_slot" -> {
				Slot slot = timetableService.resolveSlot(in.optUuid("slotId"), in.optDate("date"), in.optTime("startTime"));
				TimetableService.CancelResult result = timetableService.cancelSlot(slot);
				Lesson displaced = result.displacedLesson();
				yield json(Map.of(
						"cancelled", describe(slot),
						"lessonNowUnscheduled", displaced == null ? "none"
								: displaced.getTitle() + " (id " + displaced.getId() + ")"));
			}
			case "create_event" -> eventJson(eventService.createEvent(
					in.requireString("title"), in.requireDate("date"), in.optTime("startTime"), in.optTime("endTime"),
					in.optString("notes")));
			case "update_event" -> eventJson(eventService.updateEvent(
					in.requireUuid("eventId"), in.optString("title"), in.optDate("date"), in.optTime("startTime"),
					in.optTime("endTime"), in.optString("notes")));
			case "delete_event" -> json(Map.of("deleted", eventService.deleteEvent(in.requireUuid("eventId")).getTitle()));
			case "list_events" -> json(eventService.listEvents(in.requireDate("from"), in.requireDate("to")).stream()
					.map(this::eventFields)
					.toList());
			case "query_available_slots" -> json(timetableService
					.queryAvailableSlots(in.optString("slotType"), in.requireDate("from"), in.requireDate("to"))
					.stream()
					.map(s -> Map.of("slotId", s.getId().toString(), "when", describe(s)))
					.toList());
			case "get_remaining_capacity" -> json(timetableService.getRemainingCapacity(
					in.optString("slotType"), in.requireDate("from"), in.requireDate("to")));
			case "create_lesson_deck" -> {
				LessonDeck deck = deckService.buildDeck(in.requireUuid("lessonId"), parseSlides(in.rawField("slides")));
				yield json(Map.of(
						"slides", String.valueOf(deck.getSlideCount()),
						"builtFrom", deck.getTemplateFilename().equals(DeckService.BUILT_IN_NAME)
								? "the built-in plain template (no school master has been uploaded; Jen can upload one from the app's menu)"
								: "Jen's uploaded master " + deck.getTemplateFilename(),
						"next", "Call render_lesson_detail so Jen sees the outline and the download link."));
			}
			case "get_topic_objectives" -> {
				Topic topic = curriculumService.getTopic(in.requireUuid("topicId"));
				yield json(Map.of(
						"topic", topic.getTitle(),
						"objectives", topic.getObjectives().stream()
								.map(to -> Map.of(
										"topicObjectiveId", to.getId().toString(),
										"subject", to.getObjective().getSubject().getName(),
										"description", to.getObjective().getDescription(),
										"status", to.getStatus().name(),
										"lessons", curriculumService.lessonsCovering(to.getId()).stream()
												.map(l -> l.getTitle() + " (id " + l.getId() + ")")
												.toList()))
								.toList(),
						"lessons", topic.getLessons().stream()
								.map(l -> Map.of(
										"lessonId", l.getId().toString(),
										"title", l.getTitle(),
										"subject", l.getSubject(),
										"scheduled", l.getSlot() == null ? "no" : describe(l.getSlot())))
								.toList()));
			}
			case "unlink_lesson_objective" -> {
				curriculumService.unlinkLessonObjective(in.requireUuid("lessonId"), in.requireUuid("topicObjectiveId"));
				yield json(Map.of("unlinked", "true"));
			}
			case "render_week_calendar" -> timetableService.renderWeekCalendarMarkdown(in.requireDate("weekStart"));
			case "render_term_view" -> timetableService.renderTermView(
					in.requireDate("date"), in.optDate("from"), in.optDate("to"), in.optBoolean("allSlots"),
					in.optStringList("slotTypes"));
			case "create_academic_year" -> {
				AcademicYear year = curriculumService.createAcademicYear(
						in.requireString("label"), in.requireDate("startDate"), in.requireDate("endDate"));
				yield json(Map.of(
						"id", year.getId().toString(),
						"label", year.getLabel()));
			}
			case "get_current_academic_year" -> {
				AcademicYear year = curriculumService.getCurrentAcademicYear();
				yield year == null
						? json(Map.of("exists", "false"))
						: json(Map.of(
								"id", year.getId().toString(),
								"label", year.getLabel(),
								"startDate", year.getStartDate().toString(),
								"endDate", year.getEndDate().toString()));
			}
			case "create_subject" -> {
				Subject subject = curriculumService.createSubject(
						in.optUuid("academicYearId"), in.requireString("name"), in.optString("description"));
				yield json(Map.of(
						"id", subject.getId().toString(),
						"name", subject.getName()));
			}
			case "create_topic" -> {
				Topic topic = curriculumService.createTopic(
						in.optUuid("academicYearId"),
						in.requireString("title"),
						in.requireDate("startDate"),
						in.requireDate("endDate"),
						in.optString("summary"),
						in.optStringList("slotTypes"));
				yield json(Map.of(
						"id", topic.getId().toString(),
						"title", topic.getTitle(),
						"taughtIn", CurriculumService.slotTypeNames(topic)));
			}
			case "update_topic" -> {
				Topic topic = curriculumService.updateTopic(
						in.requireUuid("topicId"),
						in.optString("title"),
						in.optDate("startDate"),
						in.optDate("endDate"),
						in.optString("summary"),
						in.optStringList("slotTypes"));
				yield json(Map.of(
						"id", topic.getId().toString(),
						"title", topic.getTitle(),
						"taughtIn", CurriculumService.slotTypeNames(topic)));
			}
			case "update_topic_notes" -> {
				Topic topic = curriculumService.appendTopicNotes(in.requireUuid("topicId"), in.requireString("note"));
				yield json(Map.of("id", topic.getId().toString(), "notes", topic.getNotes()));
			}
			case "create_learning_objective" -> {
				LearningObjective objective = curriculumService.createLearningObjective(
						in.requireUuid("subjectId"), in.requireString("description"));
				yield json(Map.of(
						"id", objective.getId().toString(),
						"description", objective.getDescription()));
			}
			case "add_objective_to_topic" -> {
				TopicObjective link = curriculumService.addObjectiveToTopic(
						in.requireUuid("topicId"), in.requireUuid("objectiveId"));
				yield json(Map.of(
						"topicObjectiveId", link.getId().toString(),
						"status", link.getStatus().name()));
			}
			case "update_objective_status" -> {
				TopicObjective updated = curriculumService.updateObjectiveStatus(
						in.requireUuid("topicObjectiveId"),
						ObjectiveStatus.valueOf(in.requireString("status")),
						in.optString("notes"));
				yield json(Map.of(
						"topicObjectiveId", updated.getId().toString(),
						"status", updated.getStatus().name()));
			}
			case "create_lesson" -> {
				Lesson lesson = curriculumService.createLesson(
						in.requireUuid("topicId"),
						in.requireString("subject"),
						in.requireString("title"),
						in.optString("description"),
						in.optString("planContent"),
						in.optString("deckContent"));
				yield json(Map.of(
						"id", lesson.getId().toString(),
						"title", lesson.getTitle()));
			}
			case "update_lesson" -> {
				Lesson lesson = curriculumService.updateLesson(
						in.requireUuid("lessonId"),
						in.optString("title"),
						in.optString("description"),
						in.optString("planContent"),
						in.optString("deckContent"));
				yield json(Map.of("id", lesson.getId().toString(), "title", lesson.getTitle()));
			}
			case "link_lesson_objective" -> {
				LessonObjective link = curriculumService.linkLessonObjective(
						in.requireUuid("lessonId"), in.requireUuid("topicObjectiveId"));
				yield json(Map.of("id", link.getId().toString()));
			}
			case "list_topics" -> curriculumService.listTopicsMarkdown(in.optUuid("academicYearId"));
			case "render_topic_detail" -> curriculumService.renderTopicDetailMarkdown(in.requireUuid("topicId"));
			case "render_lesson_detail" -> curriculumService.renderLessonDetailMarkdown(in.requireUuid("lessonId"));
			default -> throw new IllegalArgumentException("Unknown tool: " + toolName);
		};
	}

	/** True for the tools whose result should also populate the viewer pane. */
	static boolean isRenderingTool(String toolName) {
		return toolName.equals("list_topics")
				|| toolName.equals("render_topic_detail")
				|| toolName.equals("render_lesson_detail")
				|| toolName.equals("render_week_calendar")
				|| toolName.equals("render_term_view");
	}

	@SuppressWarnings("unchecked")
	private List<TimetableService.TemplateSlotInput> parseTemplateSlots(JsonValue slotsValue) {
		List<JsonValue> items = (List<JsonValue>) slotsValue.asArray().orElseThrow();
		List<TimetableService.TemplateSlotInput> result = new ArrayList<>();
		for (JsonValue item : items) {
			Map<String, JsonValue> obj = (Map<String, JsonValue>) item.asObject().orElseThrow();
			result.add(new TimetableService.TemplateSlotInput(
					DayOfWeek.valueOf(obj.get("dayOfWeek").asStringOrThrow()),
					LocalTime.parse(obj.get("startTime").asStringOrThrow()),
					LocalTime.parse(obj.get("endTime").asStringOrThrow()),
					obj.get("slotType").asStringOrThrow()));
		}
		return result;
	}

	@SuppressWarnings("unchecked")
	private List<DeckService.SlideInput> parseSlides(JsonValue slidesValue) {
		if (slidesValue == null) {
			throw new IllegalArgumentException("Missing required field: slides");
		}
		List<DeckService.SlideInput> result = new ArrayList<>();
		for (JsonValue item : (List<JsonValue>) slidesValue.asArray().orElseThrow()) {
			Map<String, JsonValue> obj = (Map<String, JsonValue>) item.asObject().orElseThrow();
			List<String> bullets = obj.get("bullets") == null
					? List.of()
					: ((List<JsonValue>) obj.get("bullets").asArray().orElseThrow()).stream()
							.map(JsonValue::asStringOrThrow)
							.toList();
			result.add(new DeckService.SlideInput(
					obj.get("title").asStringOrThrow(),
					bullets,
					obj.get("notes") == null ? null : obj.get("notes").asStringOrThrow()));
		}
		return result;
	}

	private Map<String, String> eventFields(Event event) {
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("eventId", event.getId().toString());
		fields.put("title", event.getTitle());
		fields.put("date", event.getDate().getDayOfWeek().toString().substring(0, 3) + " " + event.getDate());
		fields.put("time", event.getStartTime() == null ? "all day"
				: event.getStartTime() + (event.getEndTime() == null ? "" : "-" + event.getEndTime()));
		if (event.getNotes() != null) {
			fields.put("notes", event.getNotes());
		}
		return fields;
	}

	private String eventJson(Event event) {
		return json(eventFields(event));
	}

	private static String describe(Slot slot) {
		return slot.getDate().getDayOfWeek().toString().substring(0, 3) + " " + slot.getDate() + " "
				+ slot.getStartTime() + "-" + slot.getEndTime() + " (" + slot.getSlotType().getName() + ")";
	}

	private String json(Object fields) {
		try {
			return objectMapper.writeValueAsString(fields instanceof Map<?, ?> m ? new LinkedHashMap<>(m) : fields);
		} catch (Exception e) {
			throw new IllegalStateException("Failed to serialize tool result", e);
		}
	}
}
