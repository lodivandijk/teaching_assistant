package com.teachingassistant.core;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimetableTemplateRepository extends JpaRepository<TimetableTemplate, UUID> {}
