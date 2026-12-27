package com.example.benefit.common.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.net.http.HttpClient;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Configuration
class AiConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    @Bean
    StructuredAiClient structuredAiClient(AiProperties properties, GroqProperties groq, JsonMapper jsonMapper) {
        if (!properties.enabled()) {
            return new DisabledStructuredAiClient();
        }
        return switch (properties.provider()) {
            case CLAUDE -> claude(properties);
            case GROQ -> groq(properties, groq, jsonMapper);
            case MOCK -> {
                log.warn("AI_PROVIDER is mock: AI blocks are filled with excerpts of the policy text, not AI output");
                yield new DisabledStructuredAiClient();
            }
        };
    }

    private static StructuredAiClient groq(AiProperties properties, GroqProperties groq, JsonMapper jsonMapper) {
        if (groq.apiKey().isEmpty()) {
            log.warn("AI is turned off: AI_PROVIDER is groq but GROQ_API_KEY is empty");
            return new DisabledStructuredAiClient();
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requestFactory.setReadTimeout(properties.timeout());
        RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();
        return new GroqStructuredAiClient(restClient, groq, jsonMapper, Thread::sleep);
    }

    private static StructuredAiClient claude(AiProperties properties) {
        // ANTHROPIC_API_KEY 등 자격 증명은 환경 변수에서 읽는다.
        AnthropicClient client = AnthropicOkHttpClient.builder()
                .fromEnv()
                .timeout(properties.timeout())
                .build();
        return new AnthropicStructuredAiClient(client, properties.model());
    }
}
