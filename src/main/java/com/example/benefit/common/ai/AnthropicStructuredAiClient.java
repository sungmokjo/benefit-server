package com.example.benefit.common.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import com.anthropic.models.beta.messages.StructuredTextBlock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Claude 구조화 출력 구현. 출력 스키마는 outputType 클래스에서 SDK가 만든다.
 * 안전 분류기가 요청을 거절하면 서버 측 대체 모델(fallbacks: default)로 한 번 더 시도하고, 그래도 거절되면 AI 불가로 본다.
 */
@Slf4j
@RequiredArgsConstructor
class AnthropicStructuredAiClient implements StructuredAiClient {

    private final AnthropicClient client;
    private final String model;

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public <T> T generate(AiPrompt prompt, Class<T> outputType) {
        StructuredMessageCreateParams<T> params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(prompt.maxTokens())
                .system(prompt.system())
                .outputConfig(outputType, toEffort(prompt.effort()))
                .addUserMessage(prompt.user())
                .fallbacksDefault()
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .build();
        StructuredMessage<T> message;
        try {
            message = client.beta().messages().create(params);
        } catch (AnthropicException e) {
            throw new AiUnavailableException("Claude API call failed: " + e.getClass().getSimpleName(), e);
        }
        BetaStopReason stopReason = message.stopReason().orElse(null);
        if (BetaStopReason.REFUSAL.equals(stopReason) || BetaStopReason.MAX_TOKENS.equals(stopReason)) {
            throw new AiUnavailableException("Claude stopped without a usable answer: " + stopReason);
        }
        try {
            return message.content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(StructuredTextBlock::text)
                    .findFirst()
                    .orElseThrow(() -> new AiUnavailableException("Claude returned no text block"));
        } catch (AnthropicException e) {
            throw new AiUnavailableException("Claude output did not match " + outputType.getSimpleName(), e);
        }
    }

    private static BetaOutputConfig.Effort toEffort(AiEffort effort) {
        return switch (effort) {
            case LOW -> BetaOutputConfig.Effort.LOW;
            case MEDIUM -> BetaOutputConfig.Effort.MEDIUM;
            case HIGH -> BetaOutputConfig.Effort.HIGH;
        };
    }
}
