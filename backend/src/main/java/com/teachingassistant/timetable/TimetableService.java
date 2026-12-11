package com.teachingassistant.timetable;

import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.AcademicYearRepository;
import com.teachingassistant.core.Event;
import com.teachingassistant.core.EventRepository;
import com.teachingassistant.core.Holiday;
import com.teachingassistant.core.HolidayRepository;
import com.teachingassistant.core.Lesson;
import com.teachingassistant.core.LessonRepository;
import com.teachingassistant.core.Slot;
import com.teachingassistant.core.SlotRepository;
import com.teachingassistant.core.SlotStatus;
import com.teachingassistant.core.SlotType;
import com.teachingassistant.core.SlotTypeRepository;
import com.teachingassistant.core.SubjectCategory;
import com.teachingassistant.core.TemplateSlot;
import com.teachingassistant.core.TimetableTemplate;
import com.teachingassistant.core.TimetableTemplateRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Slot types, timetable template, slot generation, holidays, lesson
 * scheduling and the mid-week tools (cancel, move, find free slots), plus
 * the weekly calendar render. Backs the "Timetable & calendar" tool group
 * in docs/technical-spec.md §5.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class TimetableService {

	private final AcademicYearRepository academicYearRepository;
	private final TimetableTemplateRepository timetableTemplateRepository;
	private final HolidayRepository holidayRepository;
	private final SlotRepository slotRepository;
	private final SlotTypeRepository slotTypeRepository;
	private final LessonRepository lessonRepository;
	private final EventRepository eventRepository;

	// ---- Slot types ----------------------------------------------------

	@Transactional(readOnly = true)
	public List<SlotType> listSlotTypes() {
		return slotTypeRepository.findAllByOrderByCategoryAscNameAsc();
	}

	public SlotType addSlotType(String name, SubjectCategory category) {
		if (slotTypeRepository.findByNameIgnoreCase(name.strip()).isPresent()) {
			throw new IllegalArgumentException("A slot type called \"" + name + "\" already exists.");
		}
		return slotTypeRepository.save(SlotType.builder()
				.id(UUID.randomUUID())
				.name(name.strip())
				.category(category)
				.build());
	}

	/** Renames and/or recategorises; every slot of this type follows, since they reference it. */
	public SlotType updateSlotType(String name, String newName, SubjectCategory category) {
		SlotType type = requireSlotType(name);
		if (newName != null && !newName.isBlank() && !newName.strip().equalsIgnoreCase(type.getName())) {
			if (slotTypeRepository.findByNameIgnoreCase(newName.strip()).isPresent()) {
				throw new IllegalArgumentException("A slot type called \"" + newName + "\" already exists.");
			}
			type.setName(newName.strip());
		} else if (newName != null && !newName.isBlank()) {
			type.setName(newName.strip()); // same name, different capitalisation
		}
		if (category != null) {
			type.setCategory(category);
		}
		return type;
	}

	public SlotType requireSlotType(String name) {
		return slotTypeRepository.findByNameIgnoreCase(name.strip())
				.orElseThrow(() -> new IllegalArgumentException("No slot type called \"" + name
						+ "\". Existing types: " + listSlotTypes().stream().map(SlotType::getName)
								.collect(Collectors.joining(", "))
						+ ". Add it with add_slot_type first if it's genuinely new."));
	}

	// ---- Template & generation ----------------------------------------

	public record TemplateSlotInput(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, String slotTypeName) {}

	public TimetableTemplate setTimetableTemplate(String label, List<TemplateSlotInput> slotInputs) {
		TimetableTemplate template = TimetableTemplate.builder().label(label).build();
		for (TemplateSlotInput input : slotInputs) {
			if (!input.endTime().isAfter(input.startTime())) {
				throw new IllegalArgumentException("A slot must end after it starts: " + input);
			}
			template.getSlots().add(TemplateSlot.builder()
					.template(template)
					.dayOfWeek(input.dayOfWeek())
					.startTime(input.startTime())
					.endTime(input.endTime())
					.slotType(requireSlotType(input.slotTypeName()))
					.build());
		}
		return timetableTemplateRepository.save(template);
	}

	@Transactional(readOnly = true)
	public TimetableTemplate getCurrentTemplate() {
		return timetableTemplateRepository.findTopByOrderByCreatedAtDesc().orElse(null);
	}

	public record GenerationResult(int created, int removed, int keptWithLessons) {}

	/**
	 * (Re)builds the year's slots from a template, from {@code fromDate}
	 * (default: the year's start) to the year's end, skipping holidays. Safe
	 * to repeat: unused slots in that range are replaced, while slots that
	 * already hold a lesson are kept and not duplicated.
	 */
	public GenerationResult generateSlotsForYear(UUID academicYearId, UUID templateId, LocalDate fromDate) {
		AcademicYear year = requireYear(academicYearId);
		TimetableTemplate template = timetableTemplateRepository
				.findById(templateId)
				.orElseThrow(() -> new IllegalArgumentException("TimetableTemplate not found: " + templateId));
		LocalDate from = fromDate == null || fromDate.isBefore(year.getStartDate()) ? year.getStartDate() : fromDate;
		LocalDate to = year.getEndDate();
		List<Holiday> holidays = holidayRepository.findByAcademicYearId(academicYearId);

		Set<UUID> slotsWithLessons = lessonSlotIds(from, to);
		List<Slot> existing = slotRepository.findByDateBetweenOrderByDateAscStartTimeAsc(from, to);
		Set<String> kept = new HashSet<>();
		List<Slot> toRemove = new ArrayList<>();
		for (Slot slot : existing) {
			if (slotsWithLessons.contains(slot.getId())) {
				kept.add(slot.getDate() + "|" + slot.getStartTime());
			} else {
				toRemove.add(slot);
			}
		}
		slotRepository.deleteAll(toRemove);

		List<Slot> toCreate = new ArrayList<>();
		for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
			if (holidayOn(date, holidays) != null) {
				continue;
			}
			for (TemplateSlot templateSlot : template.getSlots()) {
				if (templateSlot.getDayOfWeek() != date.getDayOfWeek()
						|| kept.contains(date + "|" + templateSlot.getStartTime())) {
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
		return new GenerationResult(toCreate.size(), toRemove.size(), kept.size());
	}

	// ---- Holidays -------------------------------------------------------

	public record HolidayResult(Holiday holiday, int slotsRemoved, List<Lesson> displacedLessons) {}

	/** Adds a holiday and removes any slots already generated inside it; their lessons become unscheduled. */
	public HolidayResult addHoliday(UUID academicYearId, String label, LocalDate startDate, LocalDate endDate) {
		AcademicYear year = requireYear(academicYearId);
		if (endDate.isBefore(startDate)) {
			throw new IllegalArgumentException("The holiday ends before it starts.");
		}
		Holiday holiday = holidayRepository.save(Holiday.builder()
				.academicYear(year)
				.label(label)
				.startDate(startDate)
				.endDate(endDate)
				.build());

		List<Lesson> displaced = lessonRepository.findBySlotDateBetweenOrderBySlotDateAscSlotStartTimeAsc(startDate, endDate);
		displaced.forEach(lesson -> lesson.setSlot(null));
		lessonRepository.flush();
		List<Slot> slots = slotRepository.findByDateBetweenOrderByDateAscStartTimeAsc(startDate, endDate);
		slotRepository.deleteAll(slots);
		return new HolidayResult(holiday, slots.size(), displaced);
	}

	// ---- Scheduling & mid-week changes ---------------------------------

	/** Puts a lesson into a slot, moving it if it was already scheduled. */
	public Lesson scheduleLesson(UUID lessonId, Slot slot) {
		Lesson lesson = lessonRepository.findById(lessonId)
				.orElseThrow(() -> new IllegalArgumentException("Lesson not found: " + lessonId));
		if (!slot.getSlotType().isPlannable()) {
			throw new IllegalArgumentException(slot.getSlotType().getName() + " slots are routine and can't hold a lesson.");
		}
		if (slot.getStatus() == SlotStatus.CANCELLED) {
			throw new IllegalArgumentException("That slot has been cancelled.");
		}
		lessonRepository.findFirstBySlotId(slot.getId())
				.filter(other -> !other.getId().equals(lessonId))
				.ifPresent(other -> {
					throw new IllegalArgumentException("That slot already holds \"" + other.getTitle()
							+ "\". Move or unschedule it first.");
				});
		lesson.setSlot(slot);
		return lesson;
	}

	public Lesson unscheduleLesson(UUID lessonId) {
		Lesson lesson = lessonRepository.findById(lessonId)
				.orElseThrow(() -> new IllegalArgumentException("Lesson not found: " + lessonId));
		lesson.setSlot(null);
		return lesson;
	}

	public record CancelResult(Slot slot, Lesson displacedLesson) {}

	/** Cancels a slot; a lesson in it becomes unscheduled so its objectives can be replanned. */
	public CancelResult cancelSlot(Slot slot) {
		slot.setStatus(SlotStatus.CANCELLED);
		Lesson lesson = lessonRepository.findFirstBySlotId(slot.getId()).orElse(null);
		if (lesson != null) {
			lesson.setSlot(null);
		}
		return new CancelResult(slot, lesson);
	}

	/** Finds a slot by id, or by date and start time. */
	@Transactional(readOnly = true)
	public Slot resolveSlot(UUID slotId, LocalDate date, LocalTime startTime) {
		if (slotId != null) {
			return slotRepository.findById(slotId)
					.orElseThrow(() -> new IllegalArgumentException("Slot not found: " + slotId));
		}
		if (date == null || startTime == null) {
			throw new IllegalArgumentException("Give either slotId, or both date and startTime.");
		}
		List<Slot> slots = slotRepository.findByDateAndStartTime(date, startTime);
		if (slots.isEmpty()) {
			throw new IllegalArgumentException("No slot on " + date + " at " + startTime
					+ ". Use query_available_slots or render_week_calendar to see that day.");
		}
		return slots.get(0);
	}

	/** Free, plannable, not-cancelled slots in a date range, optionally of one type. */
	@Transactional(readOnly = true)
	public List<Slot> queryAvailableSlots(String slotTypeName, LocalDate from, LocalDate to) {
		SlotType type = slotTypeName == null || slotTypeName.isBlank() ? null : requireSlotType(slotTypeName);
		Set<UUID> taken = lessonSlotIds(from, to);
		return slotRepository.findByDateBetweenOrderByDateAscStartTimeAsc(from, to).stream()
				.filter(s -> s.getStatus() == SlotStatus.SCHEDULED)
				.filter(s -> s.getSlotType().isPlannable())
				.filter(s -> type == null || s.getSlotType().getId().equals(type.getId()))
				.filter(s -> !taken.contains(s.getId()))
				.toList();
	}

	public record Capacity(String slotType, int total, int withLesson, int free, int cancelled) {}

	/** Per plannable slot type: how many slots, how many already hold a lesson, how many are free. */
	@Transactional(readOnly = true)
	public List<Capacity> getRemainingCapacity(String slotTypeName, LocalDate from, LocalDate to) {
		SlotType only = slotTypeName == null || slotTypeName.isBlank() ? null : requireSlotType(slotTypeName);
		Set<UUID> taken = lessonSlotIds(from, to);
		Map<String, int[]> counts = new LinkedHashMap<>();
		for (Slot slot : slotRepository.findByDateBetweenOrderByDateAscStartTimeAsc(from, to)) {
			SlotType type = slot.getSlotType();
			if (!type.isPlannable() || (only != null && !type.getId().equals(only.getId()))) {
				continue;
			}
			int[] c = counts.computeIfAbsent(type.getName(), k -> new int[4]);
			c[0]++;
			if (slot.getStatus() == SlotStatus.CANCELLED) {
				c[3]++;
			} else if (taken.contains(slot.getId())) {
				c[1]++;
			} else {
				c[2]++;
			}
		}
		return counts.entrySet().stream()
				.map(e -> new Capacity(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3]))
				.toList();
	}

	// ---- Week calendar ---------------------------------------------------

	private static final List<DayOfWeek> WEEK_DAYS =
			List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
	private static final DateTimeFormatter HEADER_DATE = DateTimeFormatter.ofPattern("d MMM");
	private static final ZoneId SCHOOL_ZONE = ZoneId.of("Europe/London");
	private static final DateTimeFormatter TITLE_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy");

	/**
	 * Renders the week (any date in it) as a grid: times down the side, days
	 * across, cells coloured by category with a legend. Rows are the gaps
	 * between every start/end time in the week, and a slot spans as many rows
	 * as it covers, so a long period (Monday's 1:50-3:00 Science) sits beside
	 * the shorter ones on other days. Scheduled lessons show as "Subject:
	 * title"; holidays show by name across their day. Raw HTML, since GFM
	 * tables can't carry per-cell colours or row spans. Colours come from
	 * {@link SubjectCategory} inline; the rest of the look is the client's
	 * {@code .cal} styles (App.css).
	 */
	@Transactional(readOnly = true)
	public String renderWeekCalendarMarkdown(LocalDate anyDateInWeek) {
		LocalDate monday = anyDateInWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		LocalDate friday = monday.plusDays(4);
		List<Slot> slots = slotRepository.findByDateBetweenOrderByDateAscStartTimeAsc(monday, friday);
		Map<UUID, Lesson> lessonBySlot = lessonRepository
				.findBySlotDateBetweenOrderBySlotDateAscSlotStartTimeAsc(monday, friday).stream()
				.collect(Collectors.toMap(l -> l.getSlot().getId(), l -> l, (a, b) -> a));
		List<Holiday> holidays = holidayRepository.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(friday, monday);
		List<Event> events = eventRepository.findBetween(monday, friday);

		StringBuilder html = new StringBuilder("<p class=\"eyebrow\">Calendar</p>\n\n<h1 class=\"doc-title\">Week of ")
				.append(monday.format(TITLE_DATE)).append("</h1>\n\n");
		if (slots.isEmpty() && holidays.isEmpty() && events.isEmpty()) {
			html.append("<p><em>Nothing on the calendar this week. The timetable may not have been set up for these dates yet.</em></p>\n");
			return html.toString();
		}

		TreeSet<LocalTime> boundarySet = new TreeSet<>();
		slots.forEach(s -> {
			boundarySet.add(s.getStartTime());
			boundarySet.add(s.getEndTime());
		});
		List<LocalTime> bounds = new ArrayList<>(boundarySet);
		int rows = Math.max(bounds.size() - 1, 1);

		// cells[day][row]: the slot starting at that row, or a marker that it's covered by one above.
		Map<DayOfWeek, Map<Integer, Slot>> startsAt = new HashMap<>();
		Map<DayOfWeek, Set<Integer>> covered = new HashMap<>();
		for (Slot slot : slots) {
			DayOfWeek day = slot.getDate().getDayOfWeek();
			int startRow = bounds.indexOf(slot.getStartTime());
			int endRow = bounds.indexOf(slot.getEndTime());
			Set<Integer> dayCovered = covered.computeIfAbsent(day, d -> new HashSet<>());
			if (dayCovered.contains(startRow)) {
				continue; // overlapping slots on one day; show the first
			}
			startsAt.computeIfAbsent(day, d -> new HashMap<>()).put(startRow, slot);
			for (int r = startRow; r < endRow; r++) {
				dayCovered.add(r);
			}
		}

		LocalDate today = LocalDate.now(SCHOOL_ZONE);
		html.append("<table class=\"cal\">\n<thead><tr>");
		html.append("<th class=\"cal-time\"></th>");
		for (DayOfWeek day : WEEK_DAYS) {
			LocalDate date = monday.plusDays(day.getValue() - 1);
			html.append(date.equals(today) ? "<th class=\"cal-today\">" : "<th>")
					.append("<span class=\"cal-day\">").append(capitalize(day)).append("</span>")
					.append("<span class=\"cal-date\">").append(date.format(HEADER_DATE)).append("</span></th>");
		}
		html.append("</tr></thead>\n<tbody>\n");
		if (!events.isEmpty()) {
			html.append("<tr><td class=\"cal-time\">Events</td>");
			for (DayOfWeek day : WEEK_DAYS) {
				LocalDate date = monday.plusDays(day.getValue() - 1);
				List<Event> onDay = events.stream().filter(e -> e.getDate().equals(date)).toList();
				if (onDay.isEmpty()) {
					html.append("<td></td>");
					continue;
				}
				html.append("<td class=\"cal-event\">");
				onDay.forEach(e -> {
					html.append("<div>");
					if (e.getStartTime() != null) {
						html.append("<span class=\"cal-event-time\">").append(e.getStartTime()).append("</span> ");
					}
					html.append(escape(e.getTitle())).append("</div>");
				});
				html.append("</td>");
			}
			html.append("</tr>\n");
		}

		for (int row = 0; row < rows; row++) {
			html.append("<tr><td class=\"cal-time\">");
			if (bounds.size() > 1) {
				html.append(bounds.get(row)).append("<span class=\"cal-end\">").append(bounds.get(row + 1)).append("</span>");
			}
			html.append("</td>");
			for (DayOfWeek day : WEEK_DAYS) {
				LocalDate date = monday.plusDays(day.getValue() - 1);
				Holiday holiday = holidayOn(date, holidays);
				boolean hasSlots = covered.containsKey(day);
				if (holiday != null && !hasSlots) {
					if (row == 0) {
						html.append("<td rowspan=\"").append(rows).append("\" class=\"cal-holiday\">")
								.append(escape(holiday.getLabel())).append("</td>");
					}
					continue;
				}
				Slot slot = startsAt.getOrDefault(day, Map.of()).get(row);
				if (slot != null) {
					int span = bounds.indexOf(slot.getEndTime()) - row;
					html.append(slotCell(slot, lessonBySlot.get(slot.getId()), span));
				} else if (!covered.getOrDefault(day, Set.of()).contains(row)) {
					html.append("<td></td>");
				}
			}
			html.append("</tr>\n");
		}
		html.append("</tbody>\n</table>\n");

		html.append("<p class=\"cal-legend\">");
		for (SubjectCategory category : SubjectCategory.values()) {
			html.append("<span><i style=\"background:").append(category.color).append("\"></i>")
					.append(category.label).append("</span>");
		}
		html.append("</p>\n");
		return html.toString();
	}

	private String slotCell(Slot slot, Lesson lesson, int rowspan) {
		boolean cancelled = slot.getStatus() == SlotStatus.CANCELLED;
		StringBuilder cell = new StringBuilder("<td");
		if (rowspan > 1) {
			cell.append(" rowspan=\"").append(rowspan).append('"');
		}
		cell.append(" class=\"cal-slot").append(cancelled ? " cal-cancelled" : "")
				.append(slot.getSlotType().getCategory() == SubjectCategory.ROUTINE ? " cal-routine" : "").append('"');
		if (!cancelled) {
			cell.append(" style=\"background:").append(slot.getSlotType().getCategory().color).append('"');
		}
		cell.append('>');
		if (cancelled) {
			cell.append("<s>").append(escape(slot.getSlotType().getName())).append("</s> <em>cancelled</em>");
		} else if (lesson != null) {
			cell.append("<a href=\"app:lesson:").append(lesson.getId()).append("\"><strong>")
					.append(escape(lesson.getSubject())).append("</strong>").append(escape(lesson.getTitle()))
					.append("</a>");
		} else {
			cell.append(escape(slot.getSlotType().getName()));
		}
		return cell.append("</td>").toString();
	}

	// ---- Helpers -------------------------------------------------------

	private AcademicYear requireYear(UUID academicYearId) {
		return academicYearRepository
				.findById(academicYearId)
				.orElseThrow(() -> new IllegalArgumentException("AcademicYear not found: " + academicYearId));
	}

	private Set<UUID> lessonSlotIds(LocalDate from, LocalDate to) {
		return lessonRepository.findBySlotDateBetweenOrderBySlotDateAscSlotStartTimeAsc(from, to).stream()
				.map(l -> l.getSlot().getId())
				.collect(Collectors.toSet());
	}

	private static Holiday holidayOn(LocalDate date, List<Holiday> holidays) {
		return holidays.stream()
				.filter(h -> !date.isBefore(h.getStartDate()) && !date.isAfter(h.getEndDate()))
				.min(Comparator.comparing(Holiday::getStartDate))
				.orElse(null);
	}

	private static String capitalize(DayOfWeek day) {
		String name = day.name();
		return name.charAt(0) + name.substring(1, 3).toLowerCase();
	}

	static String escape(String text) {
		return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}
}
