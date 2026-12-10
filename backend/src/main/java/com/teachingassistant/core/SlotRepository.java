package com.teachingassistant.core;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlotRepository extends JpaRepository<Slot, UUID> {

	List<Slot> findByDateBetweenOrderByDateAscStartTimeAsc(LocalDate start, LocalDate end);

	List<Slot> findByDateAndStartTime(LocalDate date, LocalTime startTime);
}
