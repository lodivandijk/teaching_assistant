package com.teachingassistant.agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the raw Anthropic Java SDK client as a Spring bean — not Spring AI,
 * see docs/technical-spec.md §4. Reads {@code anthropic.api-key} from
 * application.yml (backed by the {@code ANTHROPIC_API_KEY} env var).
 */
@Configuration
public class AnthropicClientConfig {

	@Bean
	public AnthropicClient anthropicClient(@Value("${anthropic.api-key}") String apiKey) {
		if (apiKey == null || apiKey.isBlank()) {
			throw new IllegalStateException(
					"ANTHROPIC_API_KEY is not set — the agent module cannot start without it.");
		}
		return AnthropicOkHttpClient.builder().apiKey(apiKey).build();
	}
}
