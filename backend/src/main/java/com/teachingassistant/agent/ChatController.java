package com.teachingassistant.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The chat stream, plus the small conversation endpoints behind the
 * sidebar of past chats. Everything about Jen's plans still goes through
 * the chat (docs/technical-spec.md §1); these only list, open, rename and
 * delete chats.
 *
 * <p>SSE events on /api/chat/stream, all with JSON data: {@code conversation}
 * ({id, title}, first), {@code status} (string), {@code delta} (a string of
 * reply text), {@code viewer} (string, a page for the viewer pane),
 * {@code title} (string, a new chat's generated title), then {@code done} or
 * {@code error} (string).
 */
@RestController
@RequiredArgsConstructor
@Slf4j
public class ChatController {

	private static final long TURN_TIMEOUT_MS = 10 * 60 * 1000L;

	private final AgentChatService agentChatService;
	private final ConversationStore conversationStore;
	private final ObjectMapper objectMapper;

	public record ChatRequest(UUID conversationId, String message) {}

	public record RenameRequest(String title) {}

	@PostMapping(path = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream(@RequestBody ChatRequest request) {
		SseEmitter emitter = new SseEmitter(TURN_TIMEOUT_MS);
		boolean isNew = request.conversationId() == null || !conversationStore.exists(request.conversationId());
		UUID conversationId = isNew
				? conversationStore.create(AgentChatService.truncate(request.message().strip(), 60))
				: request.conversationId();

		Thread.ofVirtual().start(() -> {
			send(emitter, "conversation", Map.of(
					"id", conversationId, "title", conversationStore.title(conversationId).orElse("")));
			try {
				String reply = agentChatService.sendMessage(conversationId, request.message(), new AgentChatService.TurnListener() {
					@Override
					public void onStatus(String text) {
						send(emitter, "status", text);
					}

					@Override
					public void onTextDelta(String text) {
						send(emitter, "delta", text);
					}

					@Override
					public void onViewer(String html) {
						send(emitter, "viewer", html);
					}
				});
				if (isNew) {
					String title = agentChatService.suggestTitle(request.message(), reply);
					if (title != null) {
						conversationStore.rename(conversationId, title);
						send(emitter, "title", title);
					}
				}
				send(emitter, "done", "");
				emitter.complete();
			} catch (Exception e) {
				log.error("Chat turn failed for conversation {}", conversationId, e);
				send(emitter, "error", "Something went wrong: " + e.getMessage());
				emitter.complete();
			}
		});
		return emitter;
	}

	@GetMapping("/api/conversations")
	public List<ConversationStore.ConversationSummary> list() {
		return conversationStore.list();
	}

	@GetMapping("/api/conversations/{id}")
	public ResponseEntity<Map<String, Object>> open(@PathVariable UUID id) {
		return conversationStore.title(id)
				.<ResponseEntity<Map<String, Object>>>map(title -> ResponseEntity.ok(Map.of(
						"id", id, "title", title, "messages", agentChatService.transcript(id))))
				.orElse(ResponseEntity.notFound().build());
	}

	@PatchMapping("/api/conversations/{id}")
	public ResponseEntity<Void> rename(@PathVariable UUID id, @RequestBody RenameRequest request) {
		if (request.title() == null || request.title().isBlank()) {
			return ResponseEntity.badRequest().build();
		}
		conversationStore.rename(id, AgentChatService.truncate(request.title().strip(), 120));
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/api/conversations/{id}")
	public ResponseEntity<Void> delete(@PathVariable UUID id) {
		conversationStore.delete(id);
		return ResponseEntity.noContent().build();
	}

	private void send(SseEmitter emitter, String eventName, Object data) {
		try {
			// JSON keeps leading spaces and newlines in streamed text intact.
			emitter.send(SseEmitter.event().name(eventName).data(toJson(data), MediaType.TEXT_PLAIN));
		} catch (Exception e) {
			log.debug("Failed to send SSE event '{}' (client gone?)", eventName, e);
		}
	}

	private String toJson(Object data) {
		try {
			return objectMapper.writeValueAsString(data);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException(e);
		}
	}
}
