package com.example.benefit.common.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class GroqStructuredAiClientTest {

    private static final String URL = "https://api.groq.test/openai/v1/chat/completions";
    private static final AiPrompt PROMPT = new AiPrompt("규칙", "원문", AiEffort.MEDIUM);

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final List<Duration> waits = new ArrayList<>();
    private final GroqStructuredAiClient client = new GroqStructuredAiClient(builder.build(),
            new GroqProperties(" key ", "model-1", "https://api.groq.test/openai/v1", 4_000), jsonMapper, waits::add);

    @Test
    void 형식을_정해_보내고_답을_레코드로_읽는다() {
        server.expect(requestTo(URL))
                .andExpect(header("Authorization", "Bearer key"))
                .andExpect(jsonPath("$.model").value("model-1"))
                .andExpect(jsonPath("$.messages[0].content").value("규칙"))
                .andExpect(jsonPath("$.messages[1].content").value("원문"))
                .andExpect(jsonPath("$.reasoning_effort").value("medium"))
                .andExpect(jsonPath("$.max_completion_tokens").value(4000))
                .andExpect(jsonPath("$.response_format.json_schema.strict").value(true))
                .andExpect(jsonPath("$.response_format.json_schema.schema.required[1]").value("lines"))
                .andRespond(answer("stop", "{\"id\":null,\"lines\":[\"한 줄\"]}"));

        assertThat(client.generate(PROMPT, Answer.class)).isEqualTo(new Answer(null, List.of("한 줄")));
        server.verify();
    }

    @Test
    void 잠깐_막히면_알려_준_만큼_기다렸다_다시_부른다() {
        server.expect(requestTo(URL)).andRespond(limited("7.5"));
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(URL)).andRespond(answer("stop", "{\"id\":3,\"lines\":[]}"));

        assertThat(client.generate(PROMPT, Answer.class).id()).isEqualTo(3);
        assertThat(waits).containsExactly(Duration.ofMillis(7_500), Duration.ofSeconds(2));
    }

    @Test
    void 하루_한도처럼_오래_기다려야_하면_바로_그만둔다() {
        server.expect(requestTo(URL)).andRespond(limited("3600"));

        assertUnavailable("HTTP 429 rate_limit_exceeded");
        assertThat(waits).isEmpty();
    }

    @Test
    void 계속_막히면_세_번까지만_부른다() {
        for (int i = 0; i < 3; i++) {
            server.expect(requestTo(URL)).andRespond(limited("1"));
        }

        assertUnavailable("HTTP 429");
        server.verify();
    }

    @Test
    void 키가_틀리거나_글이_너무_길면_다시_부르지_않는다() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertUnavailable("HTTP 401");

        server.reset();
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.valueOf(413)));
        assertUnavailable("HTTP 413");
        assertThat(waits).isEmpty();
    }

    @Test
    void 답이_잘리거나_형식이_다르면_쓰지_않는다() {
        server.expect(requestTo(URL)).andRespond(answer("length", "{\"id\":1,"));
        assertUnavailable("length");

        server.reset();
        server.expect(requestTo(URL)).andRespond(answer("stop", "죄송하지만 도와드릴 수 없습니다"));
        assertUnavailable("did not match Answer");

        server.reset();
        server.expect(requestTo(URL)).andRespond(withSuccess("<html>", MediaType.TEXT_HTML));
        assertUnavailable("did not match Answer");
    }

    @Test
    void 설정을_찍어도_키는_나오지_않는다() {
        assertThat(new GroqProperties("gsk_secret", "m", "u", 1).toString()).doesNotContain("gsk_secret");
    }

    private void assertUnavailable(String message) {
        assertThatThrownBy(() -> client.generate(PROMPT, Answer.class))
                .isInstanceOf(AiUnavailableException.class).hasMessageContaining(message);
    }

    private static DefaultResponseCreator limited(String retryAfter) {
        return withStatus(HttpStatus.TOO_MANY_REQUESTS).header("retry-after", retryAfter)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"code\":\"rate_limit_exceeded\"}}");
    }

    private DefaultResponseCreator answer(String finishReason, String content) {
        return withSuccess(jsonMapper.writeValueAsString(Map.of("choices", List.of(
                Map.of("finish_reason", finishReason, "message", Map.of("content", content))))), MediaType.APPLICATION_JSON);
    }

    record Answer(Long id, List<String> lines) {
    }
}
