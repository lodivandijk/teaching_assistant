package com.teachingassistant.agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.helpers.MessageAccumulator;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.ThinkingConfigAdaptive;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUnion;
import com.anthropic.models.messages.ToolUseBlock;
import com.anthropic.models.messages.ToolUseBlockParam;
import com.anthropic.models.messages.WebFetchTool20250910;
import com.anthropic.models.messages.WebSearchTool20250305;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The manual Claude tool-use loop — see docs/technical-spec.md §4 for why
 * this is the raw Anthropic Java SDK rather than {@code BetaToolRunner} or
 * Spring AI.
 *
 * <p>What reaches Claude on each request: the fixed {@link SystemPrompt}
 * and tool list (prompt-cached), then a fresh {@link ContextSnapshot}, then
 * the saved conversation with viewer pages from earlier turns shortened to
 * a one-line note. Replies stream to the client as they're written.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentChatService {

	private static final int MAX_TOOL_ROUNDS = 15;
	private static final long MAX_TOKENS = 32_000L;
	private static final long MAX_WEB_SEARCHES_PER_TURN = 5L;
	private static final long MAX_WEB_FETCHES_PER_TURN = 5L;
	/** Caps how much of one page goes into the conversation (cost and context). */
	private static final long MAX_FETCHED_PAGE_TOKENS = 20_000L;

	private final AnthropicClient client;
	private final ToolDispatcher toolDispatcher;
	private final ConversationStore conversationStore;
	private final ContextSnapshot contextSnapshot;

	@Value("${anthropic.model}")
	private String model;

	@Value("${anthropic.title-model}")
	private String titleModel;

	public interface TurnListener {
		void onStatus(String text);

		void onTextDelta(String text);

		void onViewer(String html);
	}

	/** One entry of a saved chat as Jen sees it: her message, or the assistant's reply plus any viewer page. */
	public record TranscriptEntry(String role, String text, String viewer, Instant at) {}

	/** Runs one turn of the conversation and saves it. @return the full reply text. */
	public String sendMessage(UUID conversationId, String userMessage, TurnListener listener) {
		Instant sentAt = Instant.now();
		List<MessageParam> saved = conversationStore.messages(conversationId);
		List<MessageParam> turn = new ArrayList<>();
		turn.add(MessageParam.builder().role(MessageParam.Role.USER).content(userMessage).build());

		List<String> replyParts = new ArrayList<>();
		try {
			String reply = runTurn(shortenOldViewerPages(saved), turn, replyParts, listener);
			conversationStore.append(conversationId, turn, sentAt);
			return reply;
		} catch (RuntimeException e) {
			// Keep what completed (tools may already have changed data), and end on
			// an assistant message so the stored history stays valid to replay.
			String note = "(This reply stopped partway because of an error: " + e.getMessage() + ")";
			if (turn.get(turn.size() - 1).role().equals(MessageParam.Role.USER)) {
				turn.add(assistantText(note));
			}
			conversationStore.append(conversationId, turn, sentAt);
			throw e;
		}
	}

	private String runTurn(
			List<MessageParam> history, List<MessageParam> turn, List<String> replyParts, TurnListener listener) {
		List<ToolUnion> tools = new ArrayList<>(
				AgentToolSchemas.all().stream().map(ToolUnion::ofTool).toList());
		tools.add(ToolUnion.ofWebSearchTool20250305(WebSearchTool20250305.builder()
				.maxUses(MAX_WEB_SEARCHES_PER_TURN)
				.build()));
		tools.add(ToolUnion.ofWebFetchTool20250910(WebFetchTool20250910.builder()
				.maxUses(MAX_WEB_FETCHES_PER_TURN)
				.maxContentTokens(MAX_FETCHED_PAGE_TOKENS)
				.build()));
		// Built once per message: rebuilt between tool rounds, it would show Claude
		// what it just saved as if it had been there before.
		String snapshot = contextSnapshot.build();

		for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
			MessageCreateParams params = MessageCreateParams.builder()
					.model(model)
					.maxTokens(MAX_TOKENS)
					.systemOfTextBlockParams(List.of(
							TextBlockParam.builder()
									.text(SystemPrompt.TEXT)
									.cacheControl(CacheControlEphemeral.builder().build())
									.build(),
							TextBlockParam.builder().text(snapshot).build()))
					.thinking(ThinkingConfigAdaptive.builder().build())
					.tools(tools)
					.messages(Stream.concat(history.stream(), turn.stream()).toList())
					.build();

			Message response = stream(params, !replyParts.isEmpty(), listener);
			String responseText = joinText(response.content().stream()
					.map(block -> block.text().map(textBlock -> textBlock.text()).orElse(null))
					.toList());
			if (!responseText.isBlank()) {
				replyParts.add(responseText);
			}

			StopReason stopReason = response.stopReason().orElse(StopReason.END_TURN);

			if (stopReason.equals(StopReason.MAX_TOKENS)) {
				// A tool call cut off mid-input would save half a lesson plan, so run
				// none of them; keep only the text and say what happened.
				String note = "My reply was too long and got cut off, so I haven't saved anything from it."
						+ " Could you ask for it in smaller parts, for example one lesson at a time?";
				listener.onTextDelta("\n\n" + note);
				replyParts.add(note);
				String text = String.join("\n\n", replyParts);
				turn.add(assistantText(text));
				return text;
			}

			turn.add(toParam(response));

			if (stopReason.equals(StopReason.PAUSE_TURN)) {
				continue; // a long web search paused; send the turn back so Claude carries on
			}

			List<ToolUseBlock> toolUseBlocks = response.content().stream()
					.flatMap(block -> block.toolUse().stream())
					.toList();
			if (toolUseBlocks.isEmpty()) {
				return String.join("\n\n", replyParts);
			}

			List<ContentBlockParam> toolResults = new ArrayList<>();
			for (ToolUseBlock toolUse : toolUseBlocks) {
				listener.onStatus(ToolStatusLabels.forTool(toolUse.name()));
				String resultContent;
				boolean isError = false;
				try {
					resultContent = toolDispatcher.dispatch(toolUse.name(), toolUse._input());
					if (ToolDispatcher.isRenderingTool(toolUse.name())) {
						listener.onViewer(resultContent);
					}
				} catch (Exception e) {
					log.warn("Tool {} failed", toolUse.name(), e);
					resultContent = "Error: " + e.getMessage();
					isError = true;
				}
				toolResults.add(ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
						.toolUseId(toolUse.id())
						.content(resultContent)
						.isError(isError)
						.build()));
			}
			turn.add(MessageParam.builder()
					.role(MessageParam.Role.USER)
					.contentOfBlockParams(toolResults)
					.build());
		}

		String note = "Sorry, I got stuck working through that, it took too many steps. Could you try rephrasing?";
		replyParts.add(note);
		turn.add(assistantText(note));
		return String.join("\n\n", replyParts);
	}

	/** Streams one request, forwarding text as it arrives, and returns the complete message. */
	private Message stream(MessageCreateParams params, boolean textAlreadySent, TurnListener listener) {
		MessageAccumulator accumulator = MessageAccumulator.create();
		boolean[] sentText = {textAlreadySent};
		boolean[] lastWasText = {false};
		try (StreamResponse<RawMessageStreamEvent> events = client.messages().createStreaming(params)) {
			events.stream().forEach(event -> {
				accumulator.accumulate(event);
				event.contentBlockStart().ifPresent(start -> {
					boolean isText = start.contentBlock().text().isPresent();
					// Citations split one answer into many text blocks; only text that
					// resumes after a tool call or search starts a new paragraph.
					if (isText && sentText[0] && !lastWasText[0]) {
						listener.onTextDelta("\n\n");
					}
					lastWasText[0] = isText;
					if (start.contentBlock().thinking().isPresent()) {
						listener.onStatus("Thinking it through…");
					}
					start.contentBlock().serverToolUse().ifPresent(use -> listener.onStatus(
							use._name().toString().contains("fetch") ? "Reading that page…" : "Searching the web…"));
				});
				event.contentBlockDelta().flatMap(delta -> delta.delta().text()).ifPresent(delta -> {
					sentText[0] = true;
					listener.onTextDelta(delta.text());
				});
			});
		}
		return accumulator.message();
	}

	/**
	 * Replaces the content of viewer pages (rendering tool results) from earlier
	 * turns with a short note. They can be thousands of tokens each, and Claude
	 * can call the tool again if it needs the details. Stored history keeps the
	 * full pages, so Jen can still reopen them.
	 */
	private List<MessageParam> shortenOldViewerPages(List<MessageParam> saved) {
		Map<String, ToolUseBlockParam> toolUses = new HashMap<>();
		List<MessageParam> result = new ArrayList<>(saved.size());
		for (MessageParam message : saved) {
			if (!message.content().isBlockParams()) {
				result.add(message);
				continue;
			}
			List<ContentBlockParam> blocks = new ArrayList<>();
			boolean changed = false;
			for (ContentBlockParam block : message.content().asBlockParams()) {
				block.toolUse().ifPresent(toolUse -> toolUses.put(toolUse.id(), toolUse));
				ToolUseBlockParam toolUse =
						block.toolResult().map(r -> toolUses.get(r.toolUseId())).orElse(null);
				if (toolUse != null && ToolDispatcher.isRenderingTool(toolUse.name())) {
					blocks.add(ContentBlockParam.ofToolResult(block.toolResult().get().toBuilder()
							.content("[Shown in the viewer earlier (" + toolUse.name() + " " + toolUse._input()
									+ "). Call the tool again if you need the details.]")
							.build()));
					changed = true;
				} else {
					blocks.add(block);
				}
			}
			result.add(changed ? message.toBuilder().contentOfBlockParams(blocks).build() : message);
		}
		return result;
	}

	/** Rebuilds a saved chat for display: Jen's messages, the replies, and the last viewer page of each reply. */
	public List<TranscriptEntry> transcript(UUID conversationId) {
		List<TranscriptEntry> entries = new ArrayList<>();
		Map<String, String> toolNames = new HashMap<>();
		StringBuilder replyText = null;
		String replyViewer = null;
		Instant replyAt = null;
		for (ConversationStore.StoredMessage stored : conversationStore.storedMessages(conversationId)) {
			MessageParam message = stored.message();
			if (message.role().equals(MessageParam.Role.USER) && message.content().isString()) {
				if (replyText != null) {
					entries.add(new TranscriptEntry("assistant", replyText.toString(), replyViewer, replyAt));
				}
				entries.add(new TranscriptEntry("user", message.content().asString(), null, stored.createdAt()));
				replyText = new StringBuilder();
				replyViewer = null;
				replyAt = stored.createdAt();
				continue;
			}
			if (replyText == null) {
				continue;
			}
			replyAt = stored.createdAt();
			if (message.content().isString()) {
				if (message.role().equals(MessageParam.Role.ASSISTANT)) {
					replyText.append(replyText.isEmpty() ? "" : "\n\n").append(message.content().asString());
				}
				continue;
			}
			if (message.role().equals(MessageParam.Role.ASSISTANT)) {
				String text = joinText(message.content().asBlockParams().stream()
						.map(block -> block.text().map(textBlock -> textBlock.text()).orElse(null))
						.toList());
				if (!text.isBlank()) {
					replyText.append(replyText.isEmpty() ? "" : "\n\n").append(text);
				}
			}
			for (ContentBlockParam block : message.content().asBlockParams()) {
				block.toolUse().ifPresent(toolUse -> toolNames.put(toolUse.id(), toolUse.name()));
				var toolResult = block.toolResult();
				if (toolResult.isPresent()
						&& ToolDispatcher.isRenderingTool(toolNames.getOrDefault(toolResult.get().toolUseId(), ""))
						&& toolResult.get().content().flatMap(c -> c.string()).isPresent()) {
					replyViewer = toolResult.get().content().get().asString();
				}
			}
		}
		if (replyText != null) {
			entries.add(new TranscriptEntry("assistant", replyText.toString(), replyViewer, replyAt));
		}
		return entries;
	}

	/** A short title for a new chat, from its first exchange, like ChatGPT's sidebar. */
	public String suggestTitle(String userMessage, String reply) {
		try {
			Message response = client.messages().create(MessageCreateParams.builder()
					.model(titleModel)
					.maxTokens(30L)
					.addUserMessage("Write a title of at most six words for this teaching-planning chat."
							+ " Reply with the title only, no quotes or full stop.\n\nTeacher: "
							+ truncate(userMessage, 1500) + "\n\nAssistant: " + truncate(reply, 1500))
					.build());
			String title = response.content().stream()
					.flatMap(block -> block.text().stream())
					.map(textBlock -> textBlock.text().strip())
					.findFirst()
					.orElse("");
			return title.isBlank() ? null : truncate(title.replaceAll("^\"|\"$", ""), 80);
		} catch (RuntimeException e) {
			log.warn("Could not generate a chat title", e);
			return null;
		}
	}

	/**
	 * Joins one message's text blocks (null for non-text blocks). Adjacent text
	 * blocks are fragments of one answer split by citations, so they join
	 * directly; text separated by a tool call or search starts a new paragraph.
	 */
	static String joinText(List<String> blockTexts) {
		StringBuilder out = new StringBuilder();
		boolean gap = false;
		for (String text : blockTexts) {
			if (text == null) {
				gap = true;
				continue;
			}
			if (gap && !out.toString().isBlank()) {
				out.append("\n\n");
			}
			out.append(text);
			gap = false;
		}
		return out.toString().strip();
	}

	static String truncate(String text, int max) {
		return text.length() <= max ? text : text.substring(0, max - 1) + "…";
	}

	/**
	 * The response as an assistant message to send back. The SDK's stream
	 * accumulator leaves {@code input} unset for a tool called with no
	 * arguments, which the API rejects, so those get an empty object.
	 */
	private static MessageParam toParam(Message response) {
		List<ContentBlockParam> blocks = response.content().stream()
				.map(block -> block.toolUse()
						.filter(toolUse -> toolUse._input().isMissing())
						.map(toolUse -> ContentBlockParam.ofToolUse(ToolUseBlockParam.builder()
								.id(toolUse.id())
								.name(toolUse.name())
								.input(JsonValue.from(Map.of()))
								.build()))
						.orElseGet(block::toParam))
				.toList();
		return MessageParam.builder().role(MessageParam.Role.ASSISTANT).contentOfBlockParams(blocks).build();
	}

	private static MessageParam assistantText(String text) {
		return MessageParam.builder().role(MessageParam.Role.ASSISTANT).content(text).build();
	}
}
