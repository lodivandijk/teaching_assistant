package com.teachingassistant.core;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeckTemplateRepository extends JpaRepository<DeckTemplate, UUID> {

	Optional<DeckTemplate> findTopByOrderByUploadedAtDesc();
}
