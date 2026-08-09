package com.teachingassistant.agent;

import com.anthropic.core.JsonValue;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.LearningObjective;
import com.teachingassistant.core.Lesson;
import com.teachingassistant.core.LessonObjective;
import com.teachingassistant.core.ObjectiveStatus;
import com.teachingassistant.core.Holiday;
import com.teachingassistant.core.SlotType;
import com.teachingassistant.core.Subject;
import com.teachingassistant.core.TimetableTemplate;
import com.teachingassistant.core.Topic;
import com.teachingassistant.core.TopicObjective;
import com.teachingassistant.curriculum.CurriculumService;
import com.teachingassistant.timetable.TimetableService;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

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
	private final ObjectMapper objectMapper;

	/** @return the tool_result content, or throws — the caller marks the result is_error. */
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
				int count = timetableService.generateSlotsForYear(
						in.requireUuid("academicYearId"), in.requireUuid("templateId"));
				yield json(Map.of("slotsCreated", String.valueOf(count)));
			}
			case "add_holiday" -> {
				Holiday holiday = timetableService.addHoliday(
						in.requireUuid("academicYearId"),
						in.requireString("label"),
						in.requireDate("startDate"),
						in.requireDate("endDate"));
				yield json(Map.of("id", holiday.getId().toString(), "label", holiday.getLabel()));
			}
			case "render_week_calendar" -> timetableService.renderWeekCalendarMarkdown(in.requireDate("weekStart"));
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
						in.optString("summary"));
				yield json(Map.of(
						"id", topic.getId().toString(),
						"title", topic.getTitle()));
			}
			case "update_topic" -> {
				Topic topic = curriculumService.updateTopic(
						in.requireUuid("topicId"),
						in.optString("title"),
						in.optDate("startDate"),
						in.optDate("endDate"),
						in.optString("summary"));
				yield json(Map.of("id", topic.getId().toString(), "title", topic.getTitle()));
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
				|| toolName.equals("render_week_calendar");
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
					SlotType.valueOf(obj.get("slotType").asStringOrThrow())));
		}
		return result;
	}

	private String json(Map<String, String> fields) {
		try {
			return objectMapper.writeValueAsString(new LinkedHashMap<>(fields));
		} catch (Exception e) {
			throw new IllegalStateException("Failed to serialize tool result", e);
		}
	}
}
