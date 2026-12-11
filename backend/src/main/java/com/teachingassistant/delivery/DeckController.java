package com.teachingassistant.delivery;

import com.teachingassistant.core.DeckTemplate;
import com.teachingassistant.core.LessonDeck;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * File transfer for decks, the one thing the chat can't carry: downloading
 * a lesson's .pptx, and viewing, downloading or replacing the master
 * template. Decks themselves are built through the chat (create_lesson_deck).
 */
@RestController
@RequiredArgsConstructor
public class DeckController {

	private static final MediaType PPTX =
			MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.presentationml.presentation");

	private final DeckService deckService;

	@GetMapping("/api/lessons/{lessonId}/deck.pptx")
	public ResponseEntity<byte[]> lessonDeck(@PathVariable UUID lessonId, @RequestParam(defaultValue = "deck") String name) {
		LessonDeck deck = deckService.deck(lessonId);
		if (deck == null) {
			return ResponseEntity.notFound().build();
		}
		return file(deck.getPptx(), name.replaceAll("[^A-Za-z0-9 _-]", "").strip() + ".pptx");
	}

	@GetMapping("/api/deck-template")
	public Map<String, Object> template() {
		DeckTemplate template = deckService.currentTemplate();
		Map<String, Object> info = new LinkedHashMap<>();
		info.put("filename", template == null ? DeckService.BUILT_IN_NAME : template.getFilename());
		info.put("uploadedAt", template == null ? null : template.getUploadedAt());
		info.put("builtIn", template == null);
		return info;
	}

	@GetMapping("/api/deck-template/file")
	public ResponseEntity<byte[]> templateFile() {
		DeckTemplate template = deckService.currentTemplate();
		return file(deckService.currentTemplateBytes(), template == null ? "master-template.pptx" : template.getFilename());
	}

	@PostMapping("/api/deck-template")
	public ResponseEntity<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) throws IOException {
		try {
			deckService.uploadTemplate(file.getOriginalFilename(), file.getBytes());
			return ResponseEntity.ok(template());
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
		}
	}

	@DeleteMapping("/api/deck-template")
	public Map<String, Object> reset() {
		deckService.resetTemplate();
		return template();
	}

	private static ResponseEntity<byte[]> file(byte[] bytes, String filename) {
		return ResponseEntity.ok()
				.contentType(PPTX)
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(filename.isBlank() ? "deck.pptx" : filename).build().toString())
				.body(bytes);
	}
}
