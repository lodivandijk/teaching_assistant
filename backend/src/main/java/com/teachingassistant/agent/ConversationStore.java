package com.teachingassistant.agent;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.MessageParam;
import com.fasterxml.jackson.core.JsonProcessingException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saved chats in Postgres (V2__conversations.sql). Messages are stored as
 * the SDK's own JSON for {@link MessageParam}, unmodified, so encrypted web
 * search content and thinking signatures survive the round trip.
 */
@Component
@RequiredArgsConstructor
class ConversationStore {

	record ConversationSummary(UUID id, String title, Instant updatedAt) {}

	private final JdbcTemplate jdbc;

	UUID create(String title) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO conversation (id, title) VALUES (?, ?)", id, title);
		return id;
	}

	boolean exists(UUID id) {
		Integer count = jdbc.queryForObject("SELECT count(*) FROM conversation WHERE id = ?", Integer.class, id);
		return count != null && count > 0;
	}

	List<ConversationSummary> list() {
		return jdbc.query(
				"SELECT id, title, updated_at FROM conversation ORDER BY updated_at DESC",
				(rs, i) -> new ConversationSummary(
						rs.getObject("id", UUID.class),
						rs.getString("title"),
						rs.getTimestamp("updated_at").toInstant()));
	}

	Optional<String> title(UUID id) {
		return jdbc.query("SELECT title FROM conversation WHERE id = ?", (rs, i) -> rs.getString(1), id).stream()
				.findFirst();
	}

	void rename(UUID id, String title) {
		jdbc.update("UPDATE conversation SET title = ? WHERE id = ?", title, id);
	}

	void delete(UUID id) {
		jdbc.update("DELETE FROM conversation WHERE id = ?", id);
	}

	List<MessageParam> messages(UUID id) {
		return jdbc.query(
				"SELECT message::text FROM conversation_message WHERE conversation_id = ? ORDER BY seq",
				(rs, i) -> fromJson(rs.getString(1)),
				id);
	}

	/** Appends messages after the ones already stored and bumps the chat to the top of the list. */
	@Transactional
	void append(UUID id, List<MessageParam> newMessages) {
		Integer next = jdbc.queryForObject(
				"SELECT coalesce(max(seq) + 1, 0) FROM conversation_message WHERE conversation_id = ?",
				Integer.class,
				id);
		int seq = next == null ? 0 : next;
		for (MessageParam message : newMessages) {
			jdbc.update(
					"INSERT INTO conversation_message (conversation_id, seq, message) VALUES (?, ?, ?::jsonb)",
					id,
					seq++,
					toJson(message));
		}
		jdbc.update("UPDATE conversation SET updated_at = now() WHERE id = ?", id);
	}

	private static String toJson(MessageParam message) {
		try {
			return ObjectMappers.jsonMapper().writeValueAsString(message);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Could not serialise message", e);
		}
	}

	private static MessageParam fromJson(String json) {
		try {
			return ObjectMappers.jsonMapper().readValue(json, MessageParam.class);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Could not read stored message", e);
		}
	}
}
