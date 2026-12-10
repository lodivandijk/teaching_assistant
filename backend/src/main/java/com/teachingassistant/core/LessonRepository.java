package com.teachingassistant.core;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonRepository extends JpaRepository<Lesson, UUID> {

	List<Lesson> findBySlotDateBetweenOrderBySlotDateAscSlotStartTimeAsc(LocalDate start, LocalDate end);
}
