package com.example.benefit.common.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AiConfig {

    @Bean
    StructuredAiClient structuredAiClient(AiProperties properties) {
        if (!properties.enabled()) {
            return new DisabledStructuredAiClient();
        }
        // ANTHROPIC_API_KEY 등 자격 증명은 환경 변수에서 읽는다.
        AnthropicClient client = AnthropicOkHttpClient.builder()
                .fromEnv()
                .timeout(properties.timeout())
                .build();
        return new AnthropicStructuredAiClient(client, properties.model());
    }
}
