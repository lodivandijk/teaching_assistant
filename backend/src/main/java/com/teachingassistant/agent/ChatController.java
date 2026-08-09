package com.teachingassistant.agent;

import com.teachingassistant.agent.AgentChatService.ChatTurnResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The single entry point the client talks to for everything — see
 * docs/technical-spec.md §1: there is no separate REST browsing path, every
 * request (including routine lookups) goes through this chat loop.
 */
@RestController
@RequiredArgsConstructor
@Slf4j
public class ChatController {

	private final AgentChatService agentChatService;

	public record ChatRequest(String sessionId, String message) {}

	@PostMapping(path = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream(@RequestBody ChatRequest request) {
		SseEmitter emitter = new SseEmitter(120_000L);

		Thread.ofVirtual().start(() -> {
			try {
				ChatTurnResult result = agentChatService.sendMessage(
						request.sessionId(),
						request.message(),
						toolName -> sendQuietly(emitter, "status", "Calling " + toolName + "..."));

				if (result.viewerMarkdown() != null) {
					sendQuietly(emitter, "viewer", result.viewerMarkdown());
				}
				sendQuietly(emitter, "message", result.replyText());
				emitter.complete();
			} catch (Exception e) {
				log.error("Chat turn failed for session {}", request.sessionId(), e);
				sendQuietly(emitter, "error", "Something went wrong: " + e.getMessage());
				emitter.completeWithError(e);
			}
		});

		return emitter;
	}

	private void sendQuietly(SseEmitter emitter, String eventName, String data) {
		try {
			emitter.send(SseEmitter.event().name(eventName).data(data, MediaType.TEXT_PLAIN));
		} catch (Exception e) {
			log.warn("Failed to send SSE event '{}'", eventName, e);
		}
	}
}
