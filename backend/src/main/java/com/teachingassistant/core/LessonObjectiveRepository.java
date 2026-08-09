package com.teachingassistant.core;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonObjectiveRepository extends JpaRepository<LessonObjective, UUID> {}
