package com.teachingassistant.agent;

import com.anthropic.models.messages.MessageParam;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * In-memory conversation history, keyed by session id. Prototype-only —
 * lost on restart, no persistence. Real conversation/session design is
 * still open, see docs/technical-spec.md §2's note on the agent module.
 */
@Component
class ConversationStore {

	private final Map<String, List<MessageParam>> sessions = new ConcurrentHashMap<>();

	List<MessageParam> get(String sessionId) {
		return sessions.computeIfAbsent(sessionId, id -> new ArrayList<>());
	}

	void replace(String sessionId, List<MessageParam> messages) {
		sessions.put(sessionId, messages);
	}
}
