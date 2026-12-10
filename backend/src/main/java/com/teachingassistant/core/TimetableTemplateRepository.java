package com.teachingassistant.core;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimetableTemplateRepository extends JpaRepository<TimetableTemplate, UUID> {

	Optional<TimetableTemplate> findTopByOrderByCreatedAtDesc();
}
