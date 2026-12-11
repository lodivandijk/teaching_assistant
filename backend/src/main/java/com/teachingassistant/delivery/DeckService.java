package com.teachingassistant.delivery;

import com.teachingassistant.core.DeckTemplate;
import com.teachingassistant.core.DeckTemplateRepository;
import com.teachingassistant.core.Lesson;
import com.teachingassistant.core.LessonDeck;
import com.teachingassistant.core.LessonDeckRepository;
import com.teachingassistant.core.LessonRepository;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.poi.sl.usermodel.Placeholder;
import org.apache.poi.xslf.usermodel.SlideLayout;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFNotes;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFSlideLayout;
import org.apache.poi.xslf.usermodel.XSLFSlideMaster;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds a lesson's teaching deck (.pptx) from the current master template
 * (decisions-log 2026-12-10): Claude supplies the slide content, this fills
 * the master's "Title" and "Title and Content" layouts, so every deck picks
 * up the school's fonts, colours and logo. With no uploaded master, a plain
 * built-in 16:9 one is used.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class DeckService {

	public static final String BUILT_IN_NAME = "Built-in plain template";

	public record SlideInput(String title, List<String> bullets, String notes) {}

	private final DeckTemplateRepository deckTemplateRepository;
	private final LessonDeckRepository lessonDeckRepository;
	private final LessonRepository lessonRepository;

	// ---- Master template ---------------------------------------------

	@Transactional(readOnly = true)
	public DeckTemplate currentTemplate() {
		return deckTemplateRepository.findTopByOrderByUploadedAtDesc().orElse(null);
	}

	/** Stores a new master after checking it opens and has layouts to build from. */
	public DeckTemplate uploadTemplate(String filename, byte[] content) {
		boolean hasMaster;
		try (XMLSlideShow ppt = new XMLSlideShow(new ByteArrayInputStream(content))) {
			hasMaster = !ppt.getSlideMasters().isEmpty();
		} catch (IOException | RuntimeException e) {
			throw new IllegalArgumentException("That doesn't look like a PowerPoint (.pptx) file.");
		}
		if (!hasMaster) {
			throw new IllegalArgumentException("That file has no slide master to build from.");
		}
		return deckTemplateRepository.save(DeckTemplate.builder()
				.id(UUID.randomUUID())
				.filename(filename == null || filename.isBlank() ? "template.pptx" : filename)
				.content(content)
				.uploadedAt(Instant.now())
				.build());
	}

	/** Goes back to the built-in master by removing uploaded ones. */
	public void resetTemplate() {
		deckTemplateRepository.deleteAll();
	}

	/** The current master as a file, the built-in one generated if none was uploaded. */
	@Transactional(readOnly = true)
	public byte[] currentTemplateBytes() {
		DeckTemplate template = currentTemplate();
		if (template != null) {
			return template.getContent();
		}
		try (XMLSlideShow ppt = builtInMaster()) {
			return write(ppt);
		} catch (IOException e) {
			throw new IllegalStateException("Couldn't build the built-in template.", e);
		}
	}

	// ---- Decks ------------------------------------------------------------

	/** Builds (or rebuilds) the lesson's deck and saves an outline of it in {@link Lesson#getDeckContent()}. */
	public LessonDeck buildDeck(UUID lessonId, List<SlideInput> slides) {
		Lesson lesson = lessonRepository.findById(lessonId)
				.orElseThrow(() -> new IllegalArgumentException("Lesson not found: " + lessonId));
		if (slides.isEmpty()) {
			throw new IllegalArgumentException("A deck needs at least one slide.");
		}
		DeckTemplate template = currentTemplate();
		byte[] pptx;
		try (XMLSlideShow ppt = template == null
				? builtInMaster()
				: new XMLSlideShow(new ByteArrayInputStream(template.getContent()))) {
			for (int i = ppt.getSlides().size() - 1; i >= 0; i--) {
				ppt.removeSlide(i); // a master may come with example slides
			}
			XSLFSlideMaster master = ppt.getSlideMasters().get(0);
			XSLFSlideLayout titleLayout = layout(master, SlideLayout.TITLE);
			XSLFSlideLayout contentLayout = layout(master, SlideLayout.TITLE_AND_CONTENT);

			XSLFSlide titleSlide = ppt.createSlide(titleLayout);
			fill(titleSlide, lesson.getTitle(), List.of(lesson.getSubject() + " · " + lesson.getTopic().getTitle()));
			for (SlideInput input : slides) {
				XSLFSlide slide = ppt.createSlide(contentLayout);
				fill(slide, input.title(), input.bullets() == null ? List.of() : input.bullets());
				if (input.notes() != null && !input.notes().isBlank()) {
					XSLFNotes notes = ppt.getNotesSlide(slide);
					for (XSLFTextShape shape : notes.getPlaceholders()) {
						if (shape.getTextType() == Placeholder.BODY) {
							shape.setText(input.notes());
						}
					}
				}
			}
			pptx = write(ppt);
		} catch (IOException e) {
			throw new IllegalStateException("Couldn't read the master template.", e);
		}

		lesson.setDeckContent(outline(slides));
		LessonDeck deck = LessonDeck.builder()
				.lessonId(lessonId)
				.pptx(pptx)
				.slideCount(slides.size() + 1)
				.templateFilename(template == null ? BUILT_IN_NAME : template.getFilename())
				.builtAt(Instant.now())
				.build();
		return lessonDeckRepository.save(deck);
	}

	@Transactional(readOnly = true)
	public LessonDeck deck(UUID lessonId) {
		return lessonDeckRepository.findById(lessonId).orElse(null);
	}

	// ---- Helpers ---------------------------------------------------------

	private static XSLFSlideLayout layout(XSLFSlideMaster master, SlideLayout type) {
		XSLFSlideLayout layout = master.getLayout(type);
		return layout != null ? layout : master.getSlideLayouts()[0];
	}

	/** Puts the title and bullet lines into the slide's placeholders, or a text box if it has no body. */
	private static void fill(XSLFSlide slide, String title, List<String> lines) {
		XSLFTextShape body = null;
		List<XSLFTextShape> unused = new java.util.ArrayList<>();
		for (XSLFTextShape shape : slide.getPlaceholders()) {
			// A content placeholder often has no type at all (<p:ph idx="1"/>), so
			// anything that isn't a title or a footer counts as the body.
			Placeholder type = shape.getPlaceholderDetails().getPlaceholder();
			if (type == Placeholder.TITLE || type == Placeholder.CENTERED_TITLE) {
				shape.setText(title);
			} else if (type == Placeholder.DATETIME || type == Placeholder.SLIDE_NUMBER
					|| type == Placeholder.FOOTER || type == Placeholder.HEADER) {
				continue;
			} else if (body == null) {
				body = shape;
			} else {
				unused.add(shape); // e.g. the second box of a two-content layout
			}
		}
		unused.forEach(slide::removeShape);
		if (lines.isEmpty()) {
			if (body != null) {
				slide.removeShape(body);
			}
			return;
		}
		if (body == null) {
			Dimension size = slide.getSlideShow().getPageSize();
			body = slide.createTextBox();
			body.setAnchor(new Rectangle2D.Double(
					size.width * 0.08, size.height * 0.28, size.width * 0.84, size.height * 0.62));
		}
		body.clearText();
		for (String line : lines) {
			body.addNewTextParagraph().addNewTextRun().setText(line);
		}
	}

	/** POI's default master, widened from 4:3 to 16:9 to suit classroom screens. */
	private static XMLSlideShow builtInMaster() {
		XMLSlideShow ppt = new XMLSlideShow();
		double scale = 960.0 / ppt.getPageSize().width;
		ppt.setPageSize(new Dimension(960, 540));
		for (XSLFSlideMaster master : ppt.getSlideMasters()) {
			widen(master.getShapes(), scale);
			for (XSLFSlideLayout layout : master.getSlideLayouts()) {
				widen(layout.getShapes(), scale);
			}
		}
		return ppt;
	}

	private static void widen(List<XSLFShape> shapes, double scale) {
		for (XSLFShape shape : shapes) {
			// Only shapes with their own position: a layout placeholder without one
			// inherits the master's, and setting it would scale the master again.
			if (shape instanceof XSLFTextShape text
					&& shape.getXmlObject() instanceof org.openxmlformats.schemas.presentationml.x2006.main.CTShape ct
					&& ct.getSpPr() != null
					&& ct.getSpPr().isSetXfrm()) {
				Rectangle2D a = text.getAnchor();
				text.setAnchor(new Rectangle2D.Double(a.getX() * scale, a.getY(), a.getWidth() * scale, a.getHeight()));
			}
		}
	}

	private static byte[] write(XMLSlideShow ppt) {
		try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			ppt.write(out);
			return out.toByteArray();
		} catch (IOException e) {
			throw new IllegalStateException("Couldn't write the deck.", e);
		}
	}

	/** Markdown outline of the slides, shown under the lesson plan in the viewer. */
	private static String outline(List<SlideInput> slides) {
		StringBuilder md = new StringBuilder();
		int n = 2; // slide 1 is the title slide
		for (SlideInput slide : slides) {
			md.append("**").append(n++).append(". ").append(slide.title()).append("**\n\n");
			if (slide.bullets() != null) {
				for (String bullet : slide.bullets()) {
					md.append("- ").append(bullet).append('\n');
				}
				md.append('\n');
			}
		}
		return md.toString().strip();
	}
}
