package com.example.benefit.common.ai;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Groq(OpenAI와 같은 모양의 API) 구조화 출력 구현.
 * 무료 한도는 분당 토큰이 적어서 설명을 잇달아 만들면 곧 막힌다. 잠깐 막힌 것이면 알려 준 만큼 기다렸다 다시 부르고,
 * 하루 한도처럼 오래 기다려야 하면 바로 AI 불가로 본다.
 */
@Slf4j
@RequiredArgsConstructor
class GroqStructuredAiClient implements StructuredAiClient {

    static final int MAX_ATTEMPTS = 3;
    static final Duration MAX_WAIT = Duration.ofSeconds(60);
    private static final Duration DEFAULT_WAIT = Duration.ofSeconds(2);

    private final RestClient restClient;
    private final GroqProperties properties;
    private final JsonMapper jsonMapper;
    private final Pause pause;

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public <T> T generate(AiPrompt prompt, Class<T> outputType) {
        String request = jsonMapper.writeValueAsString(requestOf(prompt, outputType));
        try {
            JsonNode choice = jsonMapper.readTree(call(request)).path("choices").path(0);
            String finishReason = choice.path("finish_reason").asString("");
            String content = choice.path("message").path("content").asString("");
            if (!finishReason.equals("stop") || content.isBlank()) {
                throw new AiUnavailableException("Groq stopped without a usable answer: " + finishReason);
            }
            return jsonMapper.readValue(content, outputType);
        } catch (JacksonException e) {
            throw new AiUnavailableException("Groq output did not match " + outputType.getSimpleName(), e);
        }
    }

    private Map<String, Object> requestOf(AiPrompt prompt, Class<?> outputType) {
        return Map.of(
                "model", properties.model(),
                "messages", List.of(
                        Map.of("role", "system", "content", prompt.system()),
                        Map.of("role", "user", "content", prompt.user())),
                "max_completion_tokens", Math.min(prompt.maxTokens(), properties.maxOutputTokens()),
                "reasoning_effort", prompt.effort().name().toLowerCase(Locale.ROOT),
                "include_reasoning", false,
                "response_format", Map.of("type", "json_schema", "json_schema", Map.of(
                        "name", outputType.getSimpleName(), "strict", true, "schema", JsonSchemas.of(outputType))));
    }

    private byte[] call(String request) {
        for (int attempt = 1; ; attempt++) {
            try {
                byte[] body = restClient.post().uri(properties.baseUrl() + "/chat/completions")
                        .headers(headers -> headers.setBearerAuth(properties.apiKey()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request.getBytes(StandardCharsets.UTF_8))
                        .retrieve()
                        .body(byte[].class);
                return body == null ? new byte[0] : body;
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                Duration wait = waitOf(e);
                if (attempt == MAX_ATTEMPTS || status != 429 && status < 500 || wait.compareTo(MAX_WAIT) > 0) {
                    throw new AiUnavailableException("Groq API call failed: HTTP " + status + " " + errorCode(e), e);
                }
                log.info("Groq answered HTTP {}: trying again in {}", status, wait);
                sleep(wait);
            } catch (RestClientException e) {
                throw new AiUnavailableException("Groq API call failed: " + e.getClass().getSimpleName(), e);
            }
        }
    }

    /** retry-after(초). 없거나 읽을 수 없으면 기본값. */
    private static Duration waitOf(RestClientResponseException e) {
        String retryAfter = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("retry-after");
        try {
            return retryAfter == null ? DEFAULT_WAIT : Duration.ofMillis((long) Math.ceil(Double.parseDouble(retryAfter) * 1000));
        } catch (NumberFormatException ignored) {
            return DEFAULT_WAIT;
        }
    }

    /** 오류 종류만 남긴다. 메시지에는 보낸 글이나 조직 번호가 섞일 수 있다. */
    private String errorCode(RestClientResponseException e) {
        try {
            return jsonMapper.readTree(e.getResponseBodyAsByteArray()).path("error").path("code").asString("");
        } catch (JacksonException ignored) {
            return "";
        }
    }

    private void sleep(Duration wait) {
        try {
            pause.sleep(wait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("Interrupted while waiting for Groq", e);
        }
    }

    @FunctionalInterface
    interface Pause {
        void sleep(Duration wait) throws InterruptedException;
    }
}
