package com.teachingassistant.core;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TopicRepository extends JpaRepository<Topic, UUID> {

	List<Topic> findByAcademicYearIdOrderByStartDateAsc(UUID academicYearId);

	List<Topic> findAllByOrderByStartDateAsc();
}
