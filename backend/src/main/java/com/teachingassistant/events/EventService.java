package com.teachingassistant.events;

import com.teachingassistant.core.Event;
import com.teachingassistant.core.EventRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-off calendar entries outside the timetable: trips, non-uniform days,
 * assemblies, parents' evenings. They show on the week calendar and feed
 * the Sunday parent update. Lessons an event replaces are cancelled
 * separately (cancel_slot), once Jen has said which.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class EventService {

	private final EventRepository eventRepository;

	public Event createEvent(String title, LocalDate date, LocalTime startTime, LocalTime endTime, String notes) {
		if (endTime != null && startTime != null && !endTime.isAfter(startTime)) {
			throw new IllegalArgumentException("endTime must be after startTime");
		}
		return eventRepository.save(Event.builder()
				.title(title)
				.date(date)
				.startTime(startTime)
				.endTime(endTime)
				.notes(notes)
				.build());
	}

	public Event updateEvent(
			UUID eventId, String title, LocalDate date, LocalTime startTime, LocalTime endTime, String notes) {
		Event event = eventRepository.findById(eventId)
				.orElseThrow(() -> new IllegalArgumentException("No event with id " + eventId));
		if (title != null) event.setTitle(title);
		if (date != null) event.setDate(date);
		if (startTime != null) event.setStartTime(startTime);
		if (endTime != null) event.setEndTime(endTime);
		if (notes != null) event.setNotes(notes);
		return event;
	}

	public Event deleteEvent(UUID eventId) {
		Event event = eventRepository.findById(eventId)
				.orElseThrow(() -> new IllegalArgumentException("No event with id " + eventId));
		eventRepository.deleteObjectiveLinks(eventId);
		eventRepository.delete(event);
		return event;
	}

	@Transactional(readOnly = true)
	public List<Event> listEvents(LocalDate from, LocalDate to) {
		return eventRepository.findBetween(from, to);
	}
}
