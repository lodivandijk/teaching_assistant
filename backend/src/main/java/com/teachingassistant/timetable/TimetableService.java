package com.teachingassistant.timetable;

import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.AcademicYearRepository;
import com.teachingassistant.core.Holiday;
import com.teachingassistant.core.HolidayRepository;
import com.teachingassistant.core.Slot;
import com.teachingassistant.core.SlotRepository;
import com.teachingassistant.core.SlotStatus;
import com.teachingassistant.core.SlotType;
import com.teachingassistant.core.TemplateSlot;
import com.teachingassistant.core.TimetableTemplate;
import com.teachingassistant.core.TimetableTemplateRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Schedule setup, slot generation, holidays, and the (HTML/markdown, for
 * now — see decisions-log.md 2026-08-09 "Build order") weekly calendar
 * render. Backs the Timetable & calendar tool group in
 * docs/technical-spec.md §5 — the prototype slice only.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class TimetableService {

	private final AcademicYearRepository academicYearRepository;
	private final TimetableTemplateRepository timetableTemplateRepository;
	private final HolidayRepository holidayRepository;
	private final SlotRepository slotRepository;

	public record TemplateSlotInput(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, SlotType slotType) {}

	public TimetableTemplate setTimetableTemplate(String label, List<TemplateSlotInput> slotInputs) {
		TimetableTemplate template = TimetableTemplate.builder().label(label).build();
		for (TemplateSlotInput input : slotInputs) {
			template.getSlots()
					.add(TemplateSlot.builder()
							.template(template)
							.dayOfWeek(input.dayOfWeek())
							.startTime(input.startTime())
							.endTime(input.endTime())
							.slotType(input.slotType())
							.build());
		}
		return timetableTemplateRepository.save(template);
	}

	public Holiday addHoliday(UUID academicYearId, String label, LocalDate startDate, LocalDate endDate) {
		AcademicYear year = academicYearRepository
				.findById(academicYearId)
				.orElseThrow(() -> new IllegalArgumentException("AcademicYear not found: " + academicYearId));
		Holiday holiday = Holiday.builder()
				.academicYear(year)
				.label(label)
				.startDate(startDate)
				.endDate(endDate)
				.build();
		return holidayRepository.save(holiday);
	}

	/** @return how many {@link Slot} rows were created. */
	public int generateSlotsForYear(UUID academicYearId, UUID templateId) {
		AcademicYear year = academicYearRepository
				.findById(academicYearId)
				.orElseThrow(() -> new IllegalArgumentException("AcademicYear not found: " + academicYearId));
		TimetableTemplate template = timetableTemplateRepository
				.findById(templateId)
				.orElseThrow(() -> new IllegalArgumentException("TimetableTemplate not found: " + templateId));
		List<Holiday> holidays = holidayRepository.findByAcademicYearId(academicYearId);

		List<Slot> toCreate = new ArrayList<>();
		for (LocalDate date = year.getStartDate(); !date.isAfter(year.getEndDate()); date = date.plusDays(1)) {
			if (isHoliday(date, holidays)) {
				continue;
			}
			for (TemplateSlot templateSlot : template.getSlots()) {
				if (templateSlot.getDayOfWeek() != date.getDayOfWeek()) {
					continue;
				}
				toCreate.add(Slot.builder()
						.date(date)
						.startTime(templateSlot.getStartTime())
						.endTime(templateSlot.getEndTime())
						.slotType(templateSlot.getSlotType())
						.status(SlotStatus.SCHEDULED)
						.generatedFrom(templateSlot)
						.build());
			}
		}
		slotRepository.saveAll(toCreate);
		return toCreate.size();
	}

	private boolean isHoliday(LocalDate date, List<Holiday> holidays) {
		return holidays.stream().anyMatch(h -> !date.isBefore(h.getStartDate()) && !date.isAfter(h.getEndDate()));
	}

	private static final List<DayOfWeek> WEEK_DAYS =
			List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

	private record TimeBand(LocalTime start, LocalTime end) {}

	private enum Category {
		CORE("Core", "#cfe2ff"),
		TOPIC("Topic", "#e5d4fb"),
		SPECIALS("Specials", "#d1f7dd"),
		ROUTINE("Routine / admin", "#e9ecef");

		final String label;
		final String color;

		Category(String label, String color) {
			this.label = label;
			this.color = color;
		}
	}

	private static final Map<SlotType, Category> CATEGORY_BY_SLOT_TYPE = Map.ofEntries(
			Map.entry(SlotType.MATHS, Category.CORE),
			Map.entry(SlotType.ENGLISH, Category.CORE),
			Map.entry(SlotType.SCIENCE, Category.CORE),
			Map.entry(SlotType.TOPIC, Category.TOPIC),
			Map.entry(SlotType.PE, Category.SPECIALS),
			Map.entry(SlotType.FRENCH, Category.SPECIALS),
			Map.entry(SlotType.RE, Category.SPECIALS),
			Map.entry(SlotType.COMPUTING, Category.SPECIALS),
			Map.entry(SlotType.ART, Category.SPECIALS),
			Map.entry(SlotType.REGISTRATION, Category.ROUTINE),
			Map.entry(SlotType.WORSHIP, Category.ROUTINE),
			Map.entry(SlotType.WHOLE_CLASS_READING, Category.ROUTINE),
			Map.entry(SlotType.SPELLING, Category.ROUTINE),
			Map.entry(SlotType.BREAK, Category.ROUTINE),
			Map.entry(SlotType.LUNCHTIME, Category.ROUTINE),
			Map.entry(SlotType.ACCELERATED_READER, Category.ROUTINE));

	/**
	 * Renders the week as a grid — times down the side, days across — matching
	 * how Jen's actual timetable is laid out (product-spec.md §3), with cells
	 * colour-coded by category and a legend, per the visual style confirmed
	 * 2026-08-09 (decisions-log.md). Raw HTML, not a markdown table — GFM
	 * tables can't carry per-cell background colours. One row per distinct
	 * time band found in the week's Slots; a blank cell means no slot at that
	 * band on that day (different days aren't required to share identical
	 * bands).
	 */
	@Transactional(readOnly = true)
	public String renderWeekCalendarMarkdown(LocalDate weekStart) {
		LocalDate weekEnd = weekStart.plusDays(6);
		List<Slot> slots = slotRepository.findByDateBetweenOrderByDateAscStartTimeAsc(weekStart, weekEnd);

		StringBuilder html = new StringBuilder("<h1>Week of ").append(weekStart).append("</h1>\n");
		if (slots.isEmpty()) {
			html.append("<p><em>No slots scheduled this week — generate_slots_for_year may not have run yet.</em></p>\n");
			return html.toString();
		}

		List<TimeBand> timeBands = slots.stream()
				.map(s -> new TimeBand(s.getStartTime(), s.getEndTime()))
				.distinct()
				.sorted(Comparator.comparing(TimeBand::start))
				.toList();

		Map<String, Slot> byDayAndBand = new HashMap<>();
		for (Slot slot : slots) {
			DayOfWeek day = slot.getDate().getDayOfWeek();
			if (WEEK_DAYS.contains(day)) {
				byDayAndBand.put(cellKey(day, slot.getStartTime(), slot.getEndTime()), slot);
			}
		}

		html.append("<table style=\"border-collapse:collapse;width:100%\">\n<thead><tr>");
		html.append("<th style=\"border:1px solid #999;padding:4px 8px\">Time</th>");
		for (DayOfWeek day : WEEK_DAYS) {
			html.append("<th style=\"border:1px solid #999;padding:4px 8px\">")
					.append(capitalize(day))
					.append("</th>");
		}
		html.append("</tr></thead>\n<tbody>\n");

		for (TimeBand band : timeBands) {
			html.append("<tr><td style=\"border:1px solid #999;padding:4px 8px;white-space:nowrap\">")
					.append(band.start())
					.append(" – ")
					.append(band.end())
					.append("</td>");
			for (DayOfWeek day : WEEK_DAYS) {
				Slot slot = byDayAndBand.get(cellKey(day, band.start(), band.end()));
				if (slot == null) {
					html.append("<td style=\"border:1px solid #999;padding:4px 8px\"></td>");
					continue;
				}
				Category category = CATEGORY_BY_SLOT_TYPE.getOrDefault(slot.getSlotType(), Category.ROUTINE);
				html.append("<td style=\"border:1px solid #999;padding:4px 8px;background:")
						.append(category.color)
						.append(";color:#1a1a1a\">")
						.append(slot.getSlotType());
				if (slot.getStatus() == SlotStatus.CANCELLED) {
					html.append(" (cancelled)");
				}
				html.append("</td>");
			}
			html.append("</tr>\n");
		}
		html.append("</tbody>\n</table>\n");

		html.append("<p><strong>Legend:</strong> ");
		for (Category category : Category.values()) {
			html.append("<span style=\"background:")
					.append(category.color)
					.append(";color:#1a1a1a;padding:2px 8px;margin-right:6px;border-radius:3px\">")
					.append(category.label)
					.append("</span>");
		}
		html.append("</p>\n");

		return html.toString();
	}

	private String capitalize(DayOfWeek day) {
		String name = day.name();
		return name.charAt(0) + name.substring(1).toLowerCase();
	}

	private String cellKey(DayOfWeek day, LocalTime start, LocalTime end) {
		return day + "|" + start + "|" + end;
	}
}
