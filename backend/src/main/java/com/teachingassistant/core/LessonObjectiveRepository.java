package com.teachingassistant.core;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonObjectiveRepository extends JpaRepository<LessonObjective, UUID> {

	List<LessonObjective> findByTopicObjectiveId(UUID topicObjectiveId);

	List<LessonObjective> findByLessonIdAndTopicObjectiveId(UUID lessonId, UUID topicObjectiveId);
}
