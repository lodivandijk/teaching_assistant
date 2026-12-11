package com.teachingassistant.agent;

import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.AcademicYearRepository;
import com.teachingassistant.core.Event;
import com.teachingassistant.core.EventRepository;
import com.teachingassistant.core.Lesson;
import com.teachingassistant.core.LessonRepository;
import com.teachingassistant.core.ObjectiveStatus;
import com.teachingassistant.core.Topic;
import com.teachingassistant.core.TopicRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * A short "where things stand right now" note sent after the cached system
 * prompt on every request: today's date, the current year, topics running
 * now or soon, events this week and next, and this week's scheduled lessons. Kept small on purpose;
 * Claude fetches details through the tools.
 */
@Component
@RequiredArgsConstructor
class ContextSnapshot {

	static final ZoneId SCHOOL_ZONE = ZoneId.of("Europe/London");
	private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy");
	private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("EEE d MMM");

	private final AcademicYearRepository academicYearRepository;
	private final TopicRepository topicRepository;
	private final LessonRepository lessonRepository;
	private final EventRepository eventRepository;

	@Transactional(readOnly = true)
	String build() {
		LocalDate today = LocalDate.now(SCHOOL_ZONE);
		LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		StringBuilder s = new StringBuilder("Current context (refreshed every message):\n");
		s.append("- Today is ").append(today.format(LONG_DATE)).append(". This week starts Monday ")
				.append(monday).append(".\n");

		AcademicYear year = academicYearRepository.findTopByOrderByStartDateDesc().orElse(null);
		if (year == null) {
			s.append("- No academic year has been set up yet.\n");
			return s.toString();
		}
		s.append("- Academic year ").append(year.getLabel()).append(" (id ").append(year.getId()).append("), ")
				.append(year.getStartDate()).append(" to ").append(year.getEndDate()).append(".\n");

		List<Topic> relevant = topicRepository.findByAcademicYearIdOrderByStartDateAsc(year.getId()).stream()
				.filter(t -> !t.getEndDate().isBefore(today) && !t.getStartDate().isAfter(today.plusWeeks(4)))
				.toList();
		if (relevant.isEmpty()) {
			s.append("- No topics running now or starting in the next four weeks.\n");
		} else {
			s.append("- Topics running now or starting within four weeks:\n");
			for (Topic topic : relevant) {
				long delivered = topic.getObjectives().stream()
						.filter(o -> o.getStatus() == ObjectiveStatus.DELIVERED)
						.count();
				s.append("  - ").append(topic.getTitle()).append(" (id ").append(topic.getId()).append(", ")
						.append(topic.getStartDate()).append(" to ").append(topic.getEndDate()).append("): ")
						.append(delivered).append('/').append(topic.getObjectives().size())
						.append(" objectives delivered, ").append(topic.getLessons().size()).append(" lessons\n");
			}
		}

		List<Event> events = eventRepository.findBetween(monday, monday.plusDays(13));
		if (events.isEmpty()) {
			s.append("- No events (trips, special days) this week or next.\n");
		} else {
			s.append("- Events this week and next:\n");
			for (Event event : events) {
				s.append("  - ").append(event.getDate().format(SHORT_DAY)).append(' ')
						.append(event.getStartTime() == null ? "all day" : event.getStartTime().toString()).append(": ")
						.append(event.getTitle()).append(" (id ").append(event.getId()).append(")")
						.append(event.getNotes() == null ? "" : ". Notes: " + event.getNotes()).append('\n');
			}
		}

		List<Lesson> thisWeek =
				lessonRepository.findBySlotDateBetweenOrderBySlotDateAscSlotStartTimeAsc(monday, monday.plusDays(6));
		if (thisWeek.isEmpty()) {
			s.append("- No lessons scheduled into slots this week.\n");
		} else {
			s.append("- Lessons scheduled this week:\n");
			for (Lesson lesson : thisWeek) {
				s.append("  - ").append(lesson.getSlot().getDate().format(SHORT_DAY)).append(' ')
						.append(lesson.getSlot().getStartTime()).append(": ").append(lesson.getSubject())
						.append(", ").append(lesson.getTitle()).append(" (id ").append(lesson.getId()).append(")\n");
			}
		}
		return s.toString();
	}
}
