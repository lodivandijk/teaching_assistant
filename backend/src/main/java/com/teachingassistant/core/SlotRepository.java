package com.teachingassistant.core;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface SlotRepository extends JpaRepository<Slot, UUID> {

	List<Slot> findByDateBetweenOrderByDateAscStartTimeAsc(LocalDate start, LocalDate end);
}
