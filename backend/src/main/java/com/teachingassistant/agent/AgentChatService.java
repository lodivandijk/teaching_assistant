package com.teachingassistant.agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.ThinkingConfigDisabled;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUnion;
import com.anthropic.models.messages.ToolUseBlock;
import com.anthropic.models.messages.ToolUseBlockParam;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The manual Claude tool-use loop — see docs/technical-spec.md §4 for why
 * this is the raw Anthropic Java SDK directly rather than
 * {@code BetaToolRunner}: the runner instantiates tool classes via
 * reflection/Jackson per call, which doesn't fit tools that need injected
 * Spring-managed services. A plain loop gives full control over dispatch.
 *
 * <p>Prototype simplifications, called out explicitly rather than left
 * silent: thinking is disabled (avoids round-tripping ThinkingBlocks —
 * revisit once the loop is proven); calls are non-streaming internally,
 * even though the client-facing endpoint is SSE (see {@link ChatController}
 * — status events per tool call substitute for real token streaming, which
 * is a reasonable next step once the loop's correctness is proven, not part
 * of this pass).
 */
@Service
@RequiredArgsConstructor
public class AgentChatService {

	private static final int MAX_TOOL_ROUNDS = 10;
	private static final long MAX_TOKENS = 8192L;

	private static final String SYSTEM_PROMPT =
			"""
			You are Jen's teaching assistant for planning her Year 4 class's curriculum. \
			You help her move from an idea or theme down to structured topics, learning \
			objectives, and lesson plans — entirely through this conversation.

			Core concepts: a Topic is what she's actually teaching (e.g. "Rainforest", \
			"Maths — Division"), usually tied to one subject but sometimes cross-cutting \
			several. A Topic has Learning Objectives (pulled in from a Subject's year-long \
			bank) and Lessons (the actual teaching sessions). Coverage tracking lives on \
			each objective's status within its topic.

			When Jen asks to see something ("what topics do I have planned", "show me the \
			rainforest topic", "show me that lesson"), use the rendering tools \
			(list_topics, render_topic_detail, render_lesson_detail) — their output is what \
			actually gets shown to her, so call them rather than describing things from \
			memory instead.

			Check get_current_academic_year before creating a new one — most tools default to \
			the current year automatically, but generate_slots_for_year and add_holiday need \
			its id explicitly, and there's no other way to discover it once it exists.

			For timetable setup: set_timetable_template first, then generate_slots_for_year \
			(add any holidays before generating, since generation skips holiday dates). When \
			Jen asks to see the calendar ("show me this week"), use render_week_calendar.

			Explain concepts in plain language whenever Jen seems unsure what something \
			means or how to use it — grounded in her own current data, not generic \
			documentation. She's not particularly technical.

			Lesson plans should include differentiation for all three ability tiers \
			(high / medium / low) written inline as prose within the plan — there's no \
			separate structured field for this.

			While Jen is still thinking something through — brainstorming a topic idea, \
			weighing options — discuss it in conversation without calling create_topic or \
			create_lesson yet. Only persist once she's actually confirmed it. There's no \
			draft/staging mechanism for this; the unsaved conversation itself is the draft.
			""";

	private final AnthropicClient client;
	private final ToolDispatcher toolDispatcher;
	private final ConversationStore conversationStore;

	@Value("${anthropic.model}")
	private String model;

	public record ChatTurnResult(String replyText, String viewerMarkdown) {}

	@FunctionalInterface
	public interface StatusListener {
		void onToolCall(String toolName);
	}

	public ChatTurnResult sendMessage(String sessionId, String userMessage, StatusListener statusListener) {
		List<MessageParam> history = new ArrayList<>(conversationStore.get(sessionId));
		history.add(MessageParam.builder()
				.role(MessageParam.Role.USER)
				.content(userMessage)
				.build());

		List<ToolUnion> tools = AgentToolSchemas.all().stream().map(ToolUnion::ofTool).toList();
		String viewerMarkdown = null;

		for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
			MessageCreateParams params = MessageCreateParams.builder()
					.model(model)
					.maxTokens(MAX_TOKENS)
					.system(SYSTEM_PROMPT)
					.thinking(ThinkingConfigDisabled.builder().build())
					.tools(tools)
					.messages(history)
					.build();

			Message response = client.messages().create(params);

			List<ToolUseBlock> toolUseBlocks = response.content().stream()
					.flatMap(block -> block.toolUse().stream())
					.toList();

			if (toolUseBlocks.isEmpty()) {
				String replyText = response.content().stream()
						.flatMap(block -> block.text().stream())
						.map(textBlock -> textBlock.text())
						.reduce("", (a, b) -> a.isEmpty() ? b : a + "\n" + b);
				conversationStore.replace(sessionId, history);
				return new ChatTurnResult(replyText, viewerMarkdown);
			}

			// Echo the assistant's turn (text + tool_use blocks) back into history.
			List<ContentBlockParam> assistantEcho = new ArrayList<>();
			for (ContentBlock block : response.content()) {
				block.text()
						.ifPresent(textBlock -> assistantEcho.add(ContentBlockParam.ofText(
								TextBlockParam.builder().text(textBlock.text()).build())));
				block.toolUse()
						.ifPresent(toolUseBlock -> assistantEcho.add(ContentBlockParam.ofToolUse(ToolUseBlockParam.builder()
								.id(toolUseBlock.id())
								.name(toolUseBlock.name())
								.input(toolUseBlock._input())
								.build())));
			}
			history.add(MessageParam.builder()
					.role(MessageParam.Role.ASSISTANT)
					.contentOfBlockParams(assistantEcho)
					.build());

			// Execute every requested tool, collect all results into one user turn.
			List<ContentBlockParam> toolResults = new ArrayList<>();
			for (ToolUseBlock toolUseBlock : toolUseBlocks) {
				statusListener.onToolCall(toolUseBlock.name());
				String resultContent;
				boolean isError = false;
				try {
					resultContent = toolDispatcher.dispatch(toolUseBlock.name(), toolUseBlock._input());
					if (ToolDispatcher.isRenderingTool(toolUseBlock.name())) {
						viewerMarkdown = resultContent;
					}
				} catch (Exception e) {
					resultContent = "Error: " + e.getMessage();
					isError = true;
				}
				toolResults.add(ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
						.toolUseId(toolUseBlock.id())
						.content(resultContent)
						.isError(isError)
						.build()));
			}
			history.add(MessageParam.builder()
					.role(MessageParam.Role.USER)
					.contentOfBlockParams(toolResults)
					.build());
		}

		conversationStore.replace(sessionId, history);
		return new ChatTurnResult(
				"Sorry, I got stuck working through that — too many steps. Could you try rephrasing?",
				viewerMarkdown);
	}
}
