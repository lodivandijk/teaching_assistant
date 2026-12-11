package com.teachingassistant.core;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EventRepository extends JpaRepository<Event, UUID> {

	/** Events on dates in [from, to], in date and time order (all-day events first). */
	@Query("SELECT e FROM Event e WHERE e.date BETWEEN :from AND :to ORDER BY e.date, e.startTime NULLS FIRST, e.title")
	List<Event> findBetween(LocalDate from, LocalDate to);

	@Modifying
	@Query("DELETE FROM EventObjective eo WHERE eo.event.id = :eventId")
	void deleteObjectiveLinks(UUID eventId);
}
