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
import java.util.List;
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

	@Transactional(readOnly = true)
	public String renderWeekCalendarMarkdown(LocalDate weekStart) {
		LocalDate weekEnd = weekStart.plusDays(6);
		List<Slot> slots = slotRepository.findByDateBetweenOrderByDateAscStartTimeAsc(weekStart, weekEnd);

		StringBuilder md = new StringBuilder("# Week of ").append(weekStart).append("\n\n");
		if (slots.isEmpty()) {
			md.append("*No slots scheduled this week — generate_slots_for_year may not have run yet.*\n");
			return md.toString();
		}

		md.append("| Date | Time | Subject | Status |\n|---|---|---|---|\n");
		for (Slot slot : slots) {
			md.append("| ")
					.append(slot.getDate())
					.append(" (")
					.append(slot.getDate().getDayOfWeek())
					.append(") | ")
					.append(slot.getStartTime())
					.append(" – ")
					.append(slot.getEndTime())
					.append(" | ")
					.append(slot.getSlotType())
					.append(" | ")
					.append(slot.getStatus())
					.append(" |\n");
		}
		return md.toString();
	}
}
