package com.teachingassistant.agent;

import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.AcademicYearRepository;
import com.teachingassistant.core.Holiday;
import com.teachingassistant.core.HolidayRepository;
import com.teachingassistant.delivery.PhoneNotifier;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every Sunday evening, drafts the coming week's update for the class
 * parents' WhatsApp group as a new chat, then notifies Jen's devices. Jen
 * checks it and shares it herself with the Share to WhatsApp button; the
 * app never posts to the group. Weeks with no school days are skipped,
 * and Jen can switch the whole thing off from the sidebar (on by default).
 */
@Component
@RequiredArgsConstructor
@Slf4j
class WeeklyParentUpdate {

	private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMMM");
	private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy");

	private final AgentChatService agentChatService;
	private final ConversationStore conversationStore;
	private final AcademicYearRepository academicYearRepository;
	private final HolidayRepository holidayRepository;
	private final PhoneNotifier phoneNotifier;
	private final JdbcTemplate jdbc;

	boolean isEnabled() {
		return jdbc.queryForList("SELECT value FROM app_setting WHERE name = 'parent_update_enabled'", String.class)
				.stream()
				.findFirst()
				.map(Boolean::parseBoolean)
				.orElse(true);
	}

	void setEnabled(boolean enabled) {
		jdbc.update("INSERT INTO app_setting (name, value) VALUES ('parent_update_enabled', ?)"
				+ " ON CONFLICT (name) DO UPDATE SET value = excluded.value", String.valueOf(enabled));
	}

	@Scheduled(cron = "${parent-update.cron}", zone = "Europe/London")
	void run() {
		if (!isEnabled()) {
			log.info("Sunday parent update is switched off");
			return;
		}
		LocalDate monday = LocalDate.now(ContextSnapshot.SCHOOL_ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		if (!isSchoolWeek(monday)) {
			log.info("No parent update for the week of {}: no school days", monday);
			return;
		}
		UUID conversationId = conversationStore.create("Parent update: week of " + monday.format(DAY_MONTH));
		try {
			agentChatService.sendMessage(conversationId, prompt(monday), new AgentChatService.TurnListener() {
				@Override
				public void onStatus(String text) {}

				@Override
				public void onTextDelta(String text) {}

				@Override
				public void onViewer(String html) {}
			});
		} catch (RuntimeException e) {
			log.error("Drafting the parent update for the week of {} failed", monday, e);
			return;
		}
		phoneNotifier.notifyAll(
				"Parent update ready",
				"Your WhatsApp update for the week of " + monday.format(DAY_MONTH) + " is ready to check and share.",
				"/?chat=" + conversationId);
	}

	/** In the academic year, with at least one weekday not covered by a holiday or INSET day. */
	private boolean isSchoolWeek(LocalDate monday) {
		AcademicYear year = academicYearRepository.findTopByOrderByStartDateDesc().orElse(null);
		if (year == null) {
			return false;
		}
		LocalDate friday = monday.plusDays(4);
		List<Holiday> holidays = holidayRepository.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(friday, monday);
		return monday.datesUntil(friday.plusDays(1))
				.anyMatch(day -> !day.isBefore(year.getStartDate())
						&& !day.isAfter(year.getEndDate())
						&& holidays.stream().noneMatch(h -> !day.isBefore(h.getStartDate()) && !day.isAfter(h.getEndDate())));
	}

	private static String prompt(LocalDate monday) {
		return "(Sent automatically on Sunday evening.) Please draft this week's update for the class parents'"
				+ " WhatsApp group, for the week starting " + monday.format(LONG_DATE) + ".";
	}
}
