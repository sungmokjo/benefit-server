package com.example.benefit.domain.aiexplanation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** AI_PROVIDER=mock: AI 키 없이 화면을 채우는 예시 설명. */
@TestPropertySource(properties = {"benefit.ai.enabled=true", "benefit.ai.provider=mock"})
class MockAiExplanationApiTest extends ApiTestSupport {

    private static final String TARGET = "만 19~34세 무주택 청년으로, 부모와 따로 사는 사람";
    private static final String SUPPORT = "월세를 매달 지원합니다. 신청은 복지로 누리집에서 합니다.";

    @Test
    void 원문에서_뽑은_예시_설명을_주고_예시임을_밝히고_저장하지_않는다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, "월 최대 20만 원, 최대 12개월");

        summary(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.label").value("예시 설명"))
                .andExpect(jsonPath("$.data.labelText").value(startsWith("AI를 연결하기 전에 보여 드리는 예시예요.")))
                .andExpect(jsonPath("$.data.summary3Lines", hasSize(3)))
                .andExpect(jsonPath("$.data.plainTarget").value(TARGET))
                .andExpect(jsonPath("$.data.fallbackReason").value(nullValue()));

        assertThat(rows("policy_ai_summaries")).as("저장하면 진짜 AI를 켠 뒤에도 예시가 남는다").isZero();
        verify(aiClient, never()).generate(any(), any());
    }

    @Test
    void 생활_예시도_예시임을_밝히고_저장하지_않는다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, null);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of(), 2, null)));

        mockMvc.perform(post("/api/v1/me/policies/{id}/ai-examples", policyId).with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.label").value("예시 설명"))
                .andExpect(jsonPath("$.data.examples", hasSize(2)))
                .andExpect(jsonPath("$.data.cautions", hasSize(1)))
                .andExpect(jsonPath("$.data.basedOn", contains("2인 가구")));

        assertThat(rows("ai_example_cache")).isZero();
        verify(aiClient, never()).generate(any(), any());
    }

    @Test
    void 원문이_짧으면_예시도_만들지_않는다() throws Exception {
        long policyId = insertPolicyWithTexts("짧은 정책", "청년", null, null);

        summary(policyId)
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.data.fallbackReason").value("SOURCE_TOO_SHORT"));
    }

    /** 만드는 동안 기다렸다가 답하는 API라 비동기 응답까지 받는다. */
    private ResultActions summary(long policyId) throws Exception {
        MvcResult started = mockMvc.perform(get("/api/v1/policies/{id}/ai-summary", policyId)).andReturn();
        return mockMvc.perform(asyncDispatch(started));
    }

    private long rows(String table) {
        return jdbcClient.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
    }
}
