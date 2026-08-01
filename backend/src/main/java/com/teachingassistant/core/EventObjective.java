package com.teachingassistant.core;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Plain association, same shape as {@link LessonObjective} but for a trip
 * that delivers an objective instead of a classroom lesson. Optional —
 * most Events never have one of these.
 */
@Entity
@Table(name = "event_objective")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventObjective {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "topic_objective_id", nullable = false)
	private TopicObjective topicObjective;

	@ManyToOne(optional = false)
	@JoinColumn(name = "event_id", nullable = false)
	private Event event;
}
