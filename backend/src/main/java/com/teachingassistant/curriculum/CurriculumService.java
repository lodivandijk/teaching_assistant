package com.teachingassistant.curriculum;

import com.teachingassistant.core.AcademicYear;
import com.teachingassistant.core.AcademicYearRepository;
import com.teachingassistant.core.LearningObjective;
import com.teachingassistant.core.LearningObjectiveRepository;
import com.teachingassistant.core.Lesson;
import com.teachingassistant.core.LessonDeck;
import com.teachingassistant.core.LessonDeckRepository;
import com.teachingassistant.core.LessonObjective;
import com.teachingassistant.core.LessonObjectiveRepository;
import com.teachingassistant.core.LessonRepository;
import com.teachingassistant.core.ObjectiveStatus;
import com.teachingassistant.core.SlotType;
import com.teachingassistant.core.SlotTypeRepository;
import com.teachingassistant.core.Subject;
import com.teachingassistant.core.SubjectCategory;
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
	private final SlotTypeRepository slotTypeRepository;
	private final LessonDeckRepository lessonDeckRepository;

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
			UUID academicYearId, String title, LocalDate startDate, LocalDate endDate, String summary,
			List<String> slotTypeNames) {
		AcademicYear year = resolveAcademicYear(academicYearId);
		Topic topic = Topic.builder()
				.academicYear(year)
				.title(title)
				.startDate(startDate)
				.endDate(endDate)
				.summary(summary)
				.build();
		if (slotTypeNames != null) {
			topic.setSlotTypes(resolveSlotTypes(slotTypeNames));
		}
		return topicRepository.save(topic);
	}

	public Topic updateTopic(
			UUID topicId, String title, LocalDate startDate, LocalDate endDate, String summary,
			List<String> slotTypeNames) {
		Topic topic = getTopic(topicId);
		if (slotTypeNames != null) {
			topic.getSlotTypes().clear();
			topic.getSlotTypes().addAll(resolveSlotTypes(slotTypeNames));
		}
		if (title != null) topic.setTitle(title);
		if (startDate != null) topic.setStartDate(startDate);
		if (endDate != null) topic.setEndDate(endDate);
		if (summary != null) topic.setSummary(summary);
		return topicRepository.save(topic);
	}

	private java.util.Set<SlotType> resolveSlotTypes(List<String> names) {
		java.util.Set<SlotType> types = new java.util.HashSet<>();
		for (String name : names) {
			SlotType type = slotTypeRepository.findByNameIgnoreCase(name.strip())
					.orElseThrow(() -> new IllegalArgumentException("No slot type called \"" + name
							+ "\". Check list_slot_types, or add it first."));
			if (!type.isPlannable()) {
				throw new IllegalArgumentException(type.getName() + " is a routine slot and never holds lessons.");
			}
			types.add(type);
		}
		return types;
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

	@Transactional(readOnly = true)
	public List<Lesson> lessonsCovering(UUID topicObjectiveId) {
		return lessonObjectiveRepository.findByTopicObjectiveId(topicObjectiveId).stream()
				.map(LessonObjective::getLesson)
				.toList();
	}

	public void unlinkLessonObjective(UUID lessonId, UUID topicObjectiveId) {
		List<LessonObjective> links = lessonObjectiveRepository.findByLessonIdAndTopicObjectiveId(lessonId, topicObjectiveId);
		if (links.isEmpty()) {
			throw new IllegalArgumentException("That lesson isn't linked to that objective.");
		}
		lessonObjectiveRepository.deleteAll(links);
	}

	// ---- Rendering (documents for the viewer pane) ------------------------
	//
	// Structural chrome (eyebrow/title/meta/summary, objective rows, tappable
	// lists) is raw HTML with CSS classes the client styles (App.css) — see
	// decisions-log.md 2026-08-09 "Chat + viewer shell visual style
	// confirmed". Subject-chip and status-pill colours are inline, same
	// pattern as the calendar (marked passes raw HTML through untouched).
	// Free-text content Claude/Jen actually wrote (planContent, deckContent,
	// topic notes) is emitted as plain markdown, NOT wrapped in a raw HTML
	// tag, and always preceded by a blank line after the last HTML block —
	// wrapping markdown-syntax content inside a raw HTML block would stop
	// CommonMark from parsing it as markdown at all.

	@Transactional(readOnly = true)
	public String listTopicsMarkdown(UUID academicYearId) {
		List<Topic> topics = academicYearId != null
				? topicRepository.findByAcademicYearIdOrderByStartDateAsc(academicYearId)
				: topicRepository.findAllByOrderByStartDateAsc();

		if (topics.isEmpty()) {
			return "<p class=\"eyebrow\">Topics</p>\n\n*No topics planned yet. Use create_topic to start one.*\n";
		}

		StringBuilder html = new StringBuilder("<p class=\"eyebrow\">Topics</p>\n\n<ul class=\"tap-list\">\n");
		for (Topic topic : topics) {
			long delivered = topic.getObjectives().stream()
					.filter(o -> o.getStatus() == ObjectiveStatus.DELIVERED)
					.count();
			int total = topic.getObjectives().size();
			html.append("<li><a href=\"app:topic:")
					.append(topic.getId())
					.append("\">")
					.append(topic.getTitle())
					.append(" <span class=\"tap-list-meta\">")
					.append(topic.getStartDate())
					.append(" – ")
					.append(topic.getEndDate())
					.append(" · ")
					.append(topic.getLessons().size())
					.append(" lesson(s) · ")
					.append(delivered)
					.append("/")
					.append(total)
					.append(" delivered</span><span class=\"chevron\">›</span></a></li>\n");
		}
		html.append("</ul>\n");
		return html.toString();
	}

	@Transactional(readOnly = true)
	public String renderTopicDetailMarkdown(UUID topicId) {
		Topic topic = getTopic(topicId);

		StringBuilder html = new StringBuilder("<p class=\"eyebrow\">Topic</p>\n\n");
		html.append("<h1 class=\"doc-title\">").append(topic.getTitle()).append("</h1>\n\n");
		html.append("<p class=\"doc-meta\">")
				.append(topic.getStartDate())
				.append(" – ")
				.append(topic.getEndDate())
				.append(topic.getSlotTypes().isEmpty() ? "" : " · taught in " + slotTypeNames(topic))
				.append("</p>\n\n");
		if (topic.getSummary() != null && !topic.getSummary().isBlank()) {
			html.append("<p class=\"doc-summary\">").append(topic.getSummary()).append("</p>\n\n");
		}

		html.append("## Objectives\n\n");
		if (topic.getObjectives().isEmpty()) {
			html.append("*None yet.*\n\n");
		} else {
			for (TopicObjective to : topic.getObjectives()) {
				String subjectName = to.getObjective().getSubject().getName();
				html.append("<div class=\"objective-row\">")
						.append(subjectChipHtml(subjectName))
						.append("<span class=\"objective-text\">")
						.append(to.getObjective().getDescription())
						.append("</span>")
						.append(statusPillHtml(to.getStatus()))
						.append("</div>\n");
			}
			html.append("\n");
		}

		html.append("## Lessons\n\n");
		if (topic.getLessons().isEmpty()) {
			html.append("*None yet.*\n\n");
		} else {
			html.append("<ul class=\"tap-list\">\n");
			for (Lesson lesson : topic.getLessons()) {
				html.append("<li><a href=\"app:lesson:")
						.append(lesson.getId())
						.append("\">")
						.append(lesson.getTitle())
						.append(" <span class=\"tap-list-meta\">")
						.append(lesson.getSubject())
						.append("</span><span class=\"chevron\">›</span></a></li>\n");
			}
			html.append("</ul>\n\n");
		}

		if (topic.getNotes() != null && !topic.getNotes().isBlank()) {
			html.append("## Notes\n\n").append(topic.getNotes()).append("\n");
		}

		return html.toString();
	}

	@Transactional(readOnly = true)
	public String renderLessonDetailMarkdown(UUID lessonId) {
		Lesson lesson = getLesson(lessonId);

		StringBuilder html = new StringBuilder("<div class=\"lesson-doc\">\n\n<header class=\"lesson-head\">\n");
		html.append("<p class=\"eyebrow\">Lesson</p>\n");
		html.append("<h1 class=\"doc-title\">").append(lesson.getTitle()).append("</h1>\n");
		html.append("<div class=\"lesson-meta\">").append(subjectChipHtml(lesson.getSubject()));
		html.append("<span class=\"meta-chip\">")
				.append(lesson.getSlot() == null
						? "Not scheduled yet"
						: lesson.getSlot().getDate().format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM"))
								+ ", " + lesson.getSlot().getStartTime() + "–" + lesson.getSlot().getEndTime())
				.append("</span>");
		html.append("<a class=\"meta-chip meta-link\" href=\"app:topic:").append(lesson.getTopic().getId())
				.append("\">").append(lesson.getTopic().getTitle()).append(" ›</a></div>\n");
		if (lesson.getDescription() != null && !lesson.getDescription().isBlank()) {
			html.append("<p class=\"doc-summary\">").append(lesson.getDescription()).append("</p>\n");
		}
		html.append("</header>\n\n");

		if (lesson.getPlanContent() == null || lesson.getPlanContent().isBlank()) {
			html.append("<p class=\"plan-empty\"><em>No plan written yet.</em></p>\n\n");
		} else {
			html.append(planCardsMarkdown(lesson.getPlanContent()));
		}

		LessonDeck deck = lessonDeckRepository.findById(lesson.getId()).orElse(null);
		if (deck != null || (lesson.getDeckContent() != null && !lesson.getDeckContent().isBlank())) {
			html.append("<section class=\"plan-card deck-card\">\n<h3 class=\"plan-heading\">Slides</h3>\n");
			if (deck != null) {
				html.append("<p><a class=\"download-link\" download href=\"/api/lessons/")
						.append(lesson.getId()).append("/deck.pptx?name=")
						.append(java.net.URLEncoder.encode(lesson.getTitle(), java.nio.charset.StandardCharsets.UTF_8))
						.append("\">Download PowerPoint · ").append(deck.getSlideCount())
						.append(" slides</a></p>\n");
			}
			if (lesson.getDeckContent() != null) {
				html.append("\n").append(lesson.getDeckContent()).append("\n\n");
			}
			html.append("</section>\n\n");
		}
		html.append("</div>\n");

		return html.toString();
	}

	private static final java.util.regex.Pattern PLAN_SECTION =
			java.util.regex.Pattern.compile("^##(?!#)\\s+(?:(\\d+)[.)]\\s*)?(.+)$");

	/**
	 * The plan's Markdown with each "## n. Heading" section in its own card,
	 * the number as a badge. A plain comma-separated "Key vocabulary" line
	 * becomes word chips. Blank lines around the HTML let the Markdown
	 * inside each card still render (CommonMark HTML blocks end at a blank
	 * line). Text before the first heading stays outside any card.
	 */
	static String planCardsMarkdown(String plan) {
		StringBuilder out = new StringBuilder();
		boolean inCard = false;
		boolean vocabulary = false;
		for (String line : plan.strip().split("\\R", -1)) {
			java.util.regex.Matcher heading = PLAN_SECTION.matcher(line.strip());
			if (heading.matches()) {
				if (inCard) {
					out.append("\n</section>\n\n");
				}
				String title = heading.group(2).replace("**", "").strip();
				vocabulary = title.toLowerCase().contains("vocabulary");
				out.append("<section class=\"plan-card\">\n<h3 class=\"plan-heading\">");
				if (heading.group(1) != null) {
					out.append("<span class=\"plan-num\">").append(heading.group(1)).append("</span>");
				}
				out.append(title).append("</h3>\n\n");
				inCard = true;
				continue;
			}
			if (vocabulary && line.contains(",") && !line.strip().startsWith("-") && !line.contains("**")) {
				out.append("<p class=\"vocab\">");
				for (String word : line.split(",")) {
					if (!word.isBlank()) {
						out.append("<span>").append(word.strip()).append("</span>");
					}
				}
				out.append("</p>\n");
				continue;
			}
			out.append(line).append('\n');
		}
		if (inCard) {
			out.append("\n</section>\n\n");
		}
		return out.toString();
	}

	/** e.g. "Science, Topic", for display. */
	public static String slotTypeNames(Topic topic) {
		return topic.getSlotTypes().stream().map(SlotType::getName).sorted().collect(java.util.stream.Collectors.joining(", "));
	}

	private String subjectChipHtml(String subjectName) {
		// A slot type with the same name (e.g. "Science") sets the colour, so
		// chips follow Jen's edits; otherwise fall back to the usual names.
		SubjectCategory category = slotTypeRepository.findByNameIgnoreCase(subjectName.strip())
				.map(SlotType::getCategory)
				.orElse(SubjectCategory.fromSubjectName(subjectName));
		return "<span class=\"subject-chip\" style=\"background:" + category.color + ";color:#1a1a1a\">"
				+ subjectName + "</span>";
	}

	private String statusPillHtml(ObjectiveStatus status) {
		String background =
				switch (status) {
					case PENDING -> "#fde68a";
					case DELIVERED -> "#bbf7d0";
					case PARTIALLY_DELIVERED -> "#99f6e4";
					case SKIPPED -> "#e5e7eb";
				};
		String textColor =
				switch (status) {
					case PENDING -> "#92400e";
					case DELIVERED -> "#166534";
					case PARTIALLY_DELIVERED -> "#115e59";
					case SKIPPED -> "#4b5563";
				};
		return "<span class=\"status-pill\" style=\"background:" + background + ";color:" + textColor + "\">"
				+ status + "</span>";
	}

	private static IllegalArgumentException notFound(String type, UUID id) {
		return new IllegalArgumentException(type + " not found: " + id);
	}
}
