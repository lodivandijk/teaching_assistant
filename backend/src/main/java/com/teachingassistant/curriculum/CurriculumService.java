package com.teachingassistant.curriculum;

import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.AcademicYearRepository;
import com.teachingassistant.core.LearningObjective;
import com.teachingassistant.core.LearningObjectiveRepository;
import com.teachingassistant.core.Lesson;
import com.teachingassistant.core.LessonObjective;
import com.teachingassistant.core.LessonObjectiveRepository;
import com.teachingassistant.core.LessonRepository;
import com.teachingassistant.core.ObjectiveStatus;
import com.teachingassistant.core.Subject;
import com.teachingassistant.core.SubjectRepository;
import com.teachingassistant.core.Topic;
import com.teachingassistant.core.TopicObjective;
import com.teachingassistant.core.TopicObjectiveRepository;
import com.teachingassistant.core.TopicRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for the planning loop — topics, objectives, lessons, and
 * the markdown documents the viewer pane renders. Backs the "Planning" and
 * (document-producing half of) "Rendering" tool groups in
 * docs/technical-spec.md §5.
 *
 * <p>{@link AcademicYear}/{@link Subject} creation lives here too for now
 * rather than in a dedicated module — nothing else manages them yet, and
 * they're a small enough surface not to warrant their own module before the
 * prototype proves the core loop. Revisit if/when {@code timetable} needs
 * {@link AcademicYear} for real scheduling.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CurriculumService {

	private final AcademicYearRepository academicYearRepository;
	private final SubjectRepository subjectRepository;
	private final LearningObjectiveRepository learningObjectiveRepository;
	private final TopicRepository topicRepository;
	private final TopicObjectiveRepository topicObjectiveRepository;
	private final LessonRepository lessonRepository;
	private final LessonObjectiveRepository lessonObjectiveRepository;

	// ---- Academic year & subject -------------------------------------

	public AcademicYear createAcademicYear(String label, LocalDate startDate, LocalDate endDate) {
		AcademicYear year =
				AcademicYear.builder().label(label).startDate(startDate).endDate(endDate).build();
		return academicYearRepository.save(year);
	}

	/** If {@code academicYearId} is null, resolves to the most recently started year. */
	public AcademicYear resolveAcademicYear(UUID academicYearId) {
		if (academicYearId != null) {
			return academicYearRepository
					.findById(academicYearId)
					.orElseThrow(() -> notFound("AcademicYear", academicYearId));
		}
		return academicYearRepository
				.findTopByOrderByStartDateDesc()
				.orElseThrow(() -> new IllegalStateException(
						"No academic year exists yet — create one first with create_academic_year."));
	}

	/** @return the most recently started academic year, or null if none exists yet. */
	public AcademicYear getCurrentAcademicYear() {
		return academicYearRepository.findTopByOrderByStartDateDesc().orElse(null);
	}

	public Subject createSubject(UUID academicYearId, String name, String description) {
		AcademicYear year = resolveAcademicYear(academicYearId);
		Subject subject =
				Subject.builder().academicYear(year).name(name).description(description).build();
		return subjectRepository.save(subject);
	}

	// ---- Topics --------------------------------------------------------

	public Topic createTopic(
			UUID academicYearId, String title, LocalDate startDate, LocalDate endDate, String summary) {
		AcademicYear year = resolveAcademicYear(academicYearId);
		Topic topic = Topic.builder()
				.academicYear(year)
				.title(title)
				.startDate(startDate)
				.endDate(endDate)
				.summary(summary)
				.build();
		return topicRepository.save(topic);
	}

	public Topic updateTopic(UUID topicId, String title, LocalDate startDate, LocalDate endDate, String summary) {
		Topic topic = getTopic(topicId);
		if (title != null) topic.setTitle(title);
		if (startDate != null) topic.setStartDate(startDate);
		if (endDate != null) topic.setEndDate(endDate);
		if (summary != null) topic.setSummary(summary);
		return topicRepository.save(topic);
	}

	public Topic appendTopicNotes(UUID topicId, String note) {
		Topic topic = getTopic(topicId);
		String existing = topic.getNotes();
		topic.setNotes(existing == null || existing.isBlank() ? note : existing + "\n\n" + note);
		return topicRepository.save(topic);
	}

	public Topic getTopic(UUID topicId) {
		return topicRepository.findById(topicId).orElseThrow(() -> notFound("Topic", topicId));
	}

	// ---- Objectives ------------------------------------------------------

	public LearningObjective createLearningObjective(UUID subjectId, String description) {
		Subject subject =
				subjectRepository.findById(subjectId).orElseThrow(() -> notFound("Subject", subjectId));
		LearningObjective objective =
				LearningObjective.builder().subject(subject).description(description).build();
		return learningObjectiveRepository.save(objective);
	}

	public TopicObjective addObjectiveToTopic(UUID topicId, UUID objectiveId) {
		Topic topic = getTopic(topicId);
		LearningObjective objective = learningObjectiveRepository
				.findById(objectiveId)
				.orElseThrow(() -> notFound("LearningObjective", objectiveId));
		TopicObjective topicObjective = TopicObjective.builder()
				.topic(topic)
				.objective(objective)
				.status(ObjectiveStatus.PENDING)
				.build();
		return topicObjectiveRepository.save(topicObjective);
	}

	public TopicObjective updateObjectiveStatus(UUID topicObjectiveId, ObjectiveStatus status, String notes) {
		TopicObjective topicObjective = topicObjectiveRepository
				.findById(topicObjectiveId)
				.orElseThrow(() -> notFound("TopicObjective", topicObjectiveId));
		if (status != null) topicObjective.setStatus(status);
		if (notes != null) topicObjective.setNotes(notes);
		return topicObjectiveRepository.save(topicObjective);
	}

	// ---- Lessons ---------------------------------------------------------

	public Lesson createLesson(
			UUID topicId, String subject, String title, String description, String planContent, String deckContent) {
		Topic topic = getTopic(topicId);
		Lesson lesson = Lesson.builder()
				.topic(topic)
				.subject(subject)
				.title(title)
				.description(description)
				.planContent(planContent)
				.deckContent(deckContent)
				.build();
		return lessonRepository.save(lesson);
	}

	public Lesson updateLesson(
			UUID lessonId, String title, String description, String planContent, String deckContent) {
		Lesson lesson = getLesson(lessonId);
		if (title != null) lesson.setTitle(title);
		if (description != null) lesson.setDescription(description);
		if (planContent != null) lesson.setPlanContent(planContent);
		if (deckContent != null) lesson.setDeckContent(deckContent);
		return lessonRepository.save(lesson);
	}

	public Lesson getLesson(UUID lessonId) {
		return lessonRepository.findById(lessonId).orElseThrow(() -> notFound("Lesson", lessonId));
	}

	public LessonObjective linkLessonObjective(UUID lessonId, UUID topicObjectiveId) {
		Lesson lesson = getLesson(lessonId);
		TopicObjective topicObjective = topicObjectiveRepository
				.findById(topicObjectiveId)
				.orElseThrow(() -> notFound("TopicObjective", topicObjectiveId));
		LessonObjective link =
				LessonObjective.builder().lesson(lesson).topicObjective(topicObjective).build();
		return lessonObjectiveRepository.save(link);
	}

	// ---- Rendering (markdown documents for the viewer pane) --------------

	@Transactional(readOnly = true)
	public String listTopicsMarkdown(UUID academicYearId) {
		List<Topic> topics = academicYearId != null
				? topicRepository.findByAcademicYearIdOrderByStartDateAsc(academicYearId)
				: topicRepository.findAllByOrderByStartDateAsc();

		if (topics.isEmpty()) {
			return "No topics planned yet. Use create_topic to start one.";
		}

		StringBuilder md = new StringBuilder("# Topics\n\n");
		for (Topic topic : topics) {
			long delivered = topic.getObjectives().stream()
					.filter(o -> o.getStatus() == ObjectiveStatus.DELIVERED)
					.count();
			int total = topic.getObjectives().size();
			md.append("- **[")
					.append(topic.getTitle())
					.append("](app:topic:")
					.append(topic.getId())
					.append(")** (")
					.append(topic.getStartDate())
					.append(" – ")
					.append(topic.getEndDate())
					.append(") — ")
					.append(topic.getLessons().size())
					.append(" lesson(s), ")
					.append(delivered)
					.append("/")
					.append(total)
					.append(" objectives delivered — id: `")
					.append(topic.getId())
					.append("`\n");
		}
		return md.toString();
	}

	@Transactional(readOnly = true)
	public String renderTopicDetailMarkdown(UUID topicId) {
		Topic topic = getTopic(topicId);

		StringBuilder md = new StringBuilder("# ").append(topic.getTitle()).append("\n\n");
		md.append("*").append(topic.getStartDate()).append(" – ").append(topic.getEndDate()).append("*\n\n");
		if (topic.getSummary() != null && !topic.getSummary().isBlank()) {
			md.append(topic.getSummary()).append("\n\n");
		}

		md.append("## Objectives\n\n");
		if (topic.getObjectives().isEmpty()) {
			md.append("*None yet.*\n\n");
		} else {
			for (TopicObjective to : topic.getObjectives()) {
				md.append("- [")
						.append(to.getStatus())
						.append("] ")
						.append(to.getObjective().getDescription())
						.append(" (")
						.append(to.getObjective().getSubject().getName())
						.append(") — id: `")
						.append(to.getId())
						.append("`\n");
			}
			md.append("\n");
		}

		md.append("## Lessons\n\n");
		if (topic.getLessons().isEmpty()) {
			md.append("*None yet.*\n\n");
		} else {
			for (Lesson lesson : topic.getLessons()) {
				md.append("- **[")
						.append(lesson.getTitle())
						.append("](app:lesson:")
						.append(lesson.getId())
						.append(")** (")
						.append(lesson.getSubject())
						.append(")\n");
			}
			md.append("\n");
		}

		if (topic.getNotes() != null && !topic.getNotes().isBlank()) {
			md.append("## Notes\n\n").append(topic.getNotes()).append("\n");
		}

		return md.toString();
	}

	@Transactional(readOnly = true)
	public String renderLessonDetailMarkdown(UUID lessonId) {
		Lesson lesson = getLesson(lessonId);

		StringBuilder md = new StringBuilder("# ").append(lesson.getTitle()).append("\n\n");
		md.append("*").append(lesson.getSubject()).append(" — part of topic [")
				.append(lesson.getTopic().getTitle())
				.append("](app:topic:")
				.append(lesson.getTopic().getId())
				.append(")*\n\n");
		if (lesson.getDescription() != null && !lesson.getDescription().isBlank()) {
			md.append(lesson.getDescription()).append("\n\n");
		}

		md.append("## Plan\n\n");
		md.append(lesson.getPlanContent() == null || lesson.getPlanContent().isBlank()
						? "*No plan written yet.*"
						: lesson.getPlanContent())
				.append("\n\n");

		if (lesson.getDeckContent() != null && !lesson.getDeckContent().isBlank()) {
			md.append("## Deck\n\n").append(lesson.getDeckContent()).append("\n");
		}

		return md.toString();
	}

	private static IllegalArgumentException notFound(String type, UUID id) {
		return new IllegalArgumentException(type + " not found: " + id);
	}
}
