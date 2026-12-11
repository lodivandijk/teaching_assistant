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

	record StoredMessage(MessageParam message, Instant createdAt) {}

	List<MessageParam> messages(UUID id) {
		return storedMessages(id).stream().map(StoredMessage::message).toList();
	}

	List<StoredMessage> storedMessages(UUID id) {
		return jdbc.query(
				"SELECT message::text, created_at FROM conversation_message WHERE conversation_id = ? ORDER BY seq",
				(rs, i) -> new StoredMessage(fromJson(rs.getString(1)), rs.getTimestamp(2).toInstant()),
				id);
	}

	/**
	 * Appends messages after the ones already stored and bumps the chat to the
	 * top of the list. The first message (Jen's) is stamped {@code sentAt}; the
	 * rest are stamped now, when the reply finished.
	 */
	@Transactional
	void append(UUID id, List<MessageParam> newMessages, Instant sentAt) {
		Integer next = jdbc.queryForObject(
				"SELECT coalesce(max(seq) + 1, 0) FROM conversation_message WHERE conversation_id = ?",
				Integer.class,
				id);
		int seq = next == null ? 0 : next;
		Instant now = Instant.now();
		for (int i = 0; i < newMessages.size(); i++) {
			jdbc.update(
					"INSERT INTO conversation_message (conversation_id, seq, message, created_at) VALUES (?, ?, ?::jsonb, ?)",
					id,
					seq++,
					toJson(newMessages.get(i)),
					java.sql.Timestamp.from(i == 0 ? sentAt : now));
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

	/**
	 * Fetched web pages (web_fetch) are dropped when a chat is read back: SDK
	 * 2.34 deserialises a saved web_fetch_tool_result into the wrong variant and
	 * the API rejects it on the next turn. Claude's answer from that turn stays,
	 * the URL is in Jen's message, and Claude can fetch the page again. It also
	 * keeps whole pages out of every later request.
	 */
	private static boolean isFetch(com.fasterxml.jackson.databind.JsonNode block) {
		String type = block.path("type").asText();
		return type.equals("web_fetch_tool_result")
				|| (type.equals("server_tool_use") && block.path("name").asText().equals("web_fetch"));
	}

	private static MessageParam fromJson(String json) {
		try {
			var tree = ObjectMappers.jsonMapper().readTree(json);
			var content = tree.get("content");
			if (content != null && content.isArray()) {
				boolean hasFetch = false;
				for (var block : content) {
					hasFetch |= isFetch(block);
				}
				var kept = ObjectMappers.jsonMapper().createArrayNode();
				for (var block : content) {
					String type = block.path("type").asText();
					// The API won't accept edited thinking, so a message we edit loses its thinking too.
					boolean thinking = type.equals("thinking") || type.equals("redacted_thinking");
					if (type.equals("server_tool_use") && isFetch(block)) {
						// Leave a note so Claude knows it really did read the page.
						kept.addObject().put("type", "text").put("text", "[I read the web page "
								+ block.path("input").path("url").asText("(unknown address)")
								+ " here. Its content isn't kept in later messages; fetch it again if the details are needed.]");
					} else if (!isFetch(block) && !(hasFetch && thinking)) {
						kept.add(block);
					}
				}
				if (kept.isEmpty()) {
					kept.addObject().put("type", "text").put("text", "(read a web page)");
				}
				((com.fasterxml.jackson.databind.node.ObjectNode) tree).set("content", kept);
			}
			return ObjectMappers.jsonMapper().treeToValue(tree, MessageParam.class);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Could not read stored message", e);
		}
	}
}
