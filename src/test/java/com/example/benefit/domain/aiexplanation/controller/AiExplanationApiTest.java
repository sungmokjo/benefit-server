package com.example.benefit.domain.aiexplanation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.aiexplanation.dto.AiExampleResponse;
import com.example.benefit.domain.aiexplanation.dto.CitedSpan;
import com.example.benefit.domain.aiexplanation.dto.ExampleContent;
import com.example.benefit.domain.aiexplanation.dto.SummaryContent;
import com.example.benefit.domain.aiexplanation.service.AiExampleService;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.common.ai.AiFallbackReason;
import com.example.benefit.common.ai.AiPrompt;
import com.example.benefit.common.ai.AiUnavailableException;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

class AiExplanationApiTest extends ApiTestSupport {

    private static final String TARGET = "만 19~34세 무주택 청년으로, 부모와 따로 사는 사람";
    private static final String SUPPORT = "월세를 매달 지원합니다. 신청은 복지로 누리집에서 합니다.";
    private static final String AMOUNT = "월 최대 20만 원, 최대 12개월";

    private static final SummaryContent VALID_SUMMARY = new SummaryContent(
            List.of("월세를 매달 최대 20만 원까지 도와줘요.", "부모와 따로 사는 무주택 청년이라면 해당될 수 있어요.", "복지로 누리집에서 신청해요."),
            "만 19~34세 무주택 청년이 대상이 될 수 있어요.",
            "부모와 따로 살고 집이 없어야 해요.",
            List.of("소득 기준은 원문에서 확인하세요."),
            List.of(new CitedSpan(1, "amountText", "월 최대 20만 원"),
                    new CitedSpan(2, "target", "무주택 청년으로, 부모와 따로 사는 사람"),
                    new CitedSpan(3, "supportContent", "신청은 복지로 누리집에서 합니다.")));

    private static final SummaryContent INVALID_SUMMARY = new SummaryContent(
            List.of("월세를 매달 30만 원 도와줘요.", "청년이면 무조건 받을 수 있습니다.", "복지로에서 신청해요."),
            null, null, List.of(), VALID_SUMMARY.citedSpans());

    @Autowired
    AiExampleService exampleService;

    @Test
    void 원문이_짧으면_AI_설명을_만들지_않는다() throws Exception {
        long policyId = insertPolicyWithTexts("짧은 정책", "청년", null, null);
        given(aiClient.available()).willReturn(true);

        summary(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.data.label").value("AI 설명"))
                .andExpect(jsonPath("$.data.summary3Lines", empty()))
                .andExpect(jsonPath("$.data.fallbackReason").value("SOURCE_TOO_SHORT"));
        verify(aiClient, never()).generate(any(), any());
    }

    @Test
    void AI를_쓸_수_없으면_LLM_UNAVAILABLE이다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);

        summary(policyId)
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.data.fallbackReason").value("LLM_UNAVAILABLE"));
    }

    @Test
    void 처음_연_사람도_설명을_보고_다음부터는_저장해_둔_설명을_준다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        answer(VALID_SUMMARY);

        for (int i = 0; i < 2; i++) {
            summary(policyId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.available").value(true))
                    .andExpect(jsonPath("$.data.labelText").value("AI가 원문을 쉽게 풀어 쓴 설명이에요. 정확한 기준은 원문을 확인하세요."))
                    .andExpect(jsonPath("$.data.summary3Lines", hasSize(3)))
                    .andExpect(jsonPath("$.data.plainTarget").value(VALID_SUMMARY.plainTarget()))
                    .andExpect(jsonPath("$.data.cautions", hasSize(1)))
                    .andExpect(jsonPath("$.data.citedSpans[0].field").value("amountText"))
                    .andExpect(jsonPath("$.data.generatedAt").value("2026-12-17T10:00:00+09:00"))
                    .andExpect(jsonPath("$.data.fallbackReason").value(nullValue()));
        }
        assertThat(prompts(1)).hasSize(1);
    }

    @Test
    void 언제_어떻게_신청하는지_쓸_수_있게_신청_기간과_방법도_함께_보낸다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        jdbcClient.sql("""
                        UPDATE policies SET apply_start_at = :start, apply_end_at = :end, apply_method_text = '주민센터 방문 신청'
                        WHERE id = :id
                        """)
                .param("start", NOW.minusDays(16)).param("end", NOW.plusDays(14)).param("id", policyId).update();
        given(aiClient.available()).willReturn(true);
        answer(new SummaryContent(
                List.of("월세를 매달 최대 20만 원까지 도와줘요.", "부모와 따로 사는 무주택 청년이라면 해당될 수 있어요.",
                        "2026년 12월 31일까지 주민센터에 방문해 신청해요."),
                null, null, List.of(),
                List.of(new CitedSpan(1, "amountText", "월 최대 20만 원"), new CitedSpan(2, "target", "무주택 청년"),
                        new CitedSpan(3, "applyPeriod", "2026.12.31"), new CitedSpan(3, "applyMethod", "주민센터 방문 신청"))));

        summary(policyId).andExpect(jsonPath("$.data.available").value(true));

        assertThat(prompts(1).getFirst().user())
                .contains("<field name=\"applyPeriod\">2026.12.1 ~ 2026.12.31</field>")
                .contains("<field name=\"applyMethod\">주민센터 방문 신청</field>");
    }

    @Test
    void 원문에_없는_숫자나_단정_표현이_있으면_고쳐_쓰게_하고_그래도_틀리면_숨긴다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        answer(INVALID_SUMMARY);

        for (int i = 0; i < 2; i++) {
            summary(policyId)
                    .andExpect(jsonPath("$.data.available").value(false))
                    .andExpect(jsonPath("$.data.fallbackReason").value("VALIDATION_FAILED"));
        }

        // 두 번만 만들어 본다. 두 번째에는 무엇이 걸렸는지 알려 준다
        List<AiPrompt> prompts = prompts(2);
        assertThat(prompts.get(0).user()).doesNotContain("<rejected>");
        assertThat(prompts.get(1).user()).contains("<rejected>", "없는 숫자 300000", "단정 표현 '무조건'");
        String detail = jdbcClient.sql("SELECT failure_detail FROM policy_ai_summaries WHERE policy_id = :id")
                .param("id", policyId).query(String.class).single();
        assertThat(detail).contains("원문·기준값에 없는 숫자 300000").contains("단정 표현 '무조건'");
    }

    @Test
    void 고쳐_쓴_설명이_검증을_통과하면_보여준다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(SummaryContent.class))).willReturn(INVALID_SUMMARY, VALID_SUMMARY);

        summary(policyId)
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.summary3Lines[0]").value(VALID_SUMMARY.summary3Lines().getFirst()));
    }

    @Test
    void 원문에_없는_인용은_검증에_실패한다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        answer(new SummaryContent(VALID_SUMMARY.summary3Lines(), null, null, List.of(),
                List.of(new CitedSpan(1, "amountText", "월 최대 30만 원"), new CitedSpan(2, "target", "청년"),
                        new CitedSpan(3, "unknownField", "복지로"))));

        summary(policyId).andExpect(jsonPath("$.data.fallbackReason").value("VALIDATION_FAILED"));
    }

    @Test
    void AI_호출이_실패하면_LLM_UNAVAILABLE이고_10분이_지나면_다시_만든다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(SummaryContent.class)))
                .willThrow(new AiUnavailableException("timeout"))
                .willReturn(VALID_SUMMARY);

        for (int i = 0; i < 2; i++) {
            summary(policyId).andExpect(jsonPath("$.data.fallbackReason").value("LLM_UNAVAILABLE"));
        }
        verify(aiClient, times(1)).generate(any(AiPrompt.class), eq(SummaryContent.class));

        changedAt(policyId, NOW.minusMinutes(11));
        summary(policyId).andExpect(jsonPath("$.data.available").value(true));
    }

    @Test
    void 다른_곳에서_만드는_중이면_GENERATING이고_만들다_멈춘_설명은_10분이_지나면_다시_만든다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        answer(VALID_SUMMARY);
        summary(policyId);
        jdbcClient.sql("UPDATE policy_ai_summaries SET status = 'GENERATING', content_json = NULL WHERE policy_id = :id")
                .param("id", policyId).update();

        summary(policyId)
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.data.fallbackReason").value("GENERATING"));

        changedAt(policyId, NOW.minusMinutes(11));
        summary(policyId).andExpect(jsonPath("$.data.available").value(true));
    }

    @Test
    void 원문이_바뀌면_설명을_다시_만든다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        answer(VALID_SUMMARY);
        summary(policyId);

        jdbcClient.sql("UPDATE policies SET support_content = :support WHERE id = :id")
                .param("support", SUPPORT + " 예산이 다 쓰이면 일찍 마감합니다.").param("id", policyId).update();
        summary(policyId).andExpect(jsonPath("$.data.available").value(true));

        assertThat(prompts(2).get(1).user()).contains("예산이 다 쓰이면 일찍 마감합니다.");
    }

    @Test
    void 없는_정책이면_404다() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{id}/ai-summary", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/policies/{id}/glossary", 999_999))
                .andExpect(status().isNotFound());
    }

    @Test
    void 용어는_검수된_것만_긴_것부터_겹치지_않게_위치를_준다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원",
                "기준 중위소득 60% 이하이고 소득인정액이 낮은 무주택 청년", "중위소득 기준은 매년 바뀝니다.", null);
        long otherPolicyId = insertPolicy("다른 정책");
        insertTerm("기준 중위소득", "국가가 고시하는 가구 소득의 중간값", null, true);
        insertTerm("중위소득", "소득 순으로 줄 세웠을 때 가운데 값", null, true);
        insertTerm("소득인정액", "공통 풀이", null, true);
        insertTerm("소득인정액", "이 정책에서는 재산을 뺀 소득만 봐요", policyId, true);
        insertTerm("무주택", "검수 전 풀이", null, false);
        insertTerm("청년", "다른 정책 전용 풀이", otherPolicyId, true);

        mockMvc.perform(get("/api/v1/policies/{id}/glossary", policyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.terms", hasSize(3)))
                .andExpect(jsonPath("$.data.terms[0].term").value("기준 중위소득"))
                .andExpect(jsonPath("$.data.terms[0].field").value("target"))
                .andExpect(jsonPath("$.data.terms[0].start").value(0))
                .andExpect(jsonPath("$.data.terms[0].end").value(7))
                .andExpect(jsonPath("$.data.terms[0].sourceName").value("보건복지부"))
                .andExpect(jsonPath("$.data.terms[1].term").value("소득인정액"))
                .andExpect(jsonPath("$.data.terms[1].definition").value("이 정책에서는 재산을 뺀 소득만 봐요"))
                .andExpect(jsonPath("$.data.terms[1].policySpecific").value(true))
                .andExpect(jsonPath("$.data.terms[2].term").value("중위소득"))
                .andExpect(jsonPath("$.data.terms[2].field").value("supportContent"))
                .andExpect(jsonPath("$.data.terms[2].start").value(0))
                .andExpect(jsonPath("$.data.terms[2].policySpecific").value(false));
    }

    @Test
    void 내_정보가_없으면_생활_예시_대신_보완_질문을_준다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);

        mockMvc.perform(post("/api/v1/me/policies/{id}/ai-examples", policyId).with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.data.fallbackReason").value("TOO_MANY_UNKNOWN"))
                .andExpect(jsonPath("$.data.followUpQuestions", hasSize(2)))
                .andExpect(jsonPath("$.data.followUpQuestions[0].questionId").value("householdSize"))
                .andExpect(jsonPath("$.data.followUpQuestions[0].answerType").value("NUMBER"))
                .andExpect(jsonPath("$.data.followUpQuestions[1].questionId").value("householdMonthlyIncome"))
                .andExpect(jsonPath("$.data.followUpQuestions[1].unknownReason").value("U1_NO_USER_VALUE"))
                .andExpect(jsonPath("$.data.followUpQuestions[1].askedAt").value("2026-12-17T10:00:00+09:00"));
    }

    @Test
    void 생활_예시는_일반화한_속성만_쓰고_24시간_캐시한다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 4, AmountAnswer.exact(3_200_000))));
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(ExampleContent.class))).willReturn(new ExampleContent(
                List.of("4인 가구에서 따로 사는 자녀라면 월세 부담을 덜 수 있어요.", "최대 12개월 동안 매달 월세를 도와줘요."),
                List.of()));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/me/policies/{id}/ai-examples", policyId).with(member(1L)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.available").value(true))
                    .andExpect(jsonPath("$.data.examples", hasSize(2)))
                    .andExpect(jsonPath("$.data.basedOn", contains("4인 가구", "중위소득 0~50%")))
                    .andExpect(jsonPath("$.data.cachedUntil").value("2026-12-18T10:00:00+09:00"));
        }
        verify(aiClient, times(1)).generate(any(AiPrompt.class), eq(ExampleContent.class));
        assertThat(jdbcClient.sql("SELECT content_json FROM ai_example_cache WHERE member_id = 1").query(String.class).single())
                .as("내 상황으로 만든 글이라 암호화해 둔다").startsWith("enc:").doesNotContain("월세");
    }

    @Test
    void 같은_회원의_생활_예시는_한_번에_하나씩만_만든다() {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        long other = insertPolicyWithTexts("청년 전세 지원", TARGET, SUPPORT, AMOUNT);
        enter(1L, 2, null);
        given(aiClient.available()).willReturn(true);
        List<AiExampleResponse> whileGenerating = new ArrayList<>();
        given(aiClient.generate(any(AiPrompt.class), eq(ExampleContent.class))).willAnswer(invocation -> {
            whileGenerating.add(exampleService.examples(1L, other));
            return new ExampleContent(List.of("월세 부담을 덜 수 있어요.", "매달 월세를 도와줘요."), List.of());
        });

        assertThat(exampleService.examples(1L, policyId).available()).isTrue();

        assertThat(whileGenerating).singleElement()
                .extracting(AiExampleResponse::fallbackReason).isEqualTo(AiFallbackReason.GENERATING);
    }

    @Test
    void 입력을_바꿔_가며_요청해도_생활_예시는_하루_20개까지만_만든다() {
        long memberId = 77L;
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(ExampleContent.class))).willReturn(new ExampleContent(
                List.of("월세 부담을 덜 수 있어요.", "매달 월세를 도와줘요."), List.of()));

        for (int i = 0; i < 20; i++) {
            enter(memberId, 1 + i % 10, i < 10 ? null : AmountAnswer.exact(0));
            assertThat(exampleService.examples(memberId, policyId).available()).isTrue();
        }
        enter(memberId, 1, AmountAnswer.exact(100_000_000));
        AiExampleResponse overLimit = exampleService.examples(memberId, policyId);

        assertThat(overLimit.fallbackReason()).isEqualTo(AiFallbackReason.LLM_UNAVAILABLE);
        verify(aiClient, times(20)).generate(any(AiPrompt.class), eq(ExampleContent.class));
    }

    private void enter(long memberId, int householdSize, AmountAnswer monthlyIncome) {
        given(memberProfileReader.read(memberId))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), householdSize, monthlyIncome)));
    }

    @Test
    void 생활_예시가_검증을_통과하지_못하면_VALIDATION_FAILED다() throws Exception {
        long policyId = insertPolicyWithTexts("청년 월세 지원", TARGET, SUPPORT, AMOUNT);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of(), 2, null)));
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(ExampleContent.class)))
                .willReturn(new ExampleContent(List.of("2인 가구라면 확정적으로 받아요."), List.of()));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/me/policies/{id}/ai-examples", policyId).with(member(1L)))
                    .andExpect(jsonPath("$.data.available").value(false))
                    .andExpect(jsonPath("$.data.basedOn", contains("2인 가구")))
                    .andExpect(jsonPath("$.data.fallbackReason").value("VALIDATION_FAILED"));
        }
        // 첫 요청에서 한 번 다시 만들어 보고, 그 뒤 요청에는 새로 만들지 않는다
        verify(aiClient, times(2)).generate(any(AiPrompt.class), eq(ExampleContent.class));
    }

    @Test
    void 생활_예시는_로그인해야_한다() throws Exception {
        mockMvc.perform(post("/api/v1/me/policies/{id}/ai-examples", 1)).andExpect(status().isUnauthorized());
    }

    /** 설명은 만들어질 때까지 기다렸다가 주는 비동기 응답이다. */
    private ResultActions summary(long policyId) throws Exception {
        MvcResult waiting = mockMvc.perform(get("/api/v1/policies/{id}/ai-summary", policyId))
                .andExpect(request().asyncStarted())
                .andReturn();
        return mockMvc.perform(asyncDispatch(waiting));
    }

    private void answer(SummaryContent content) {
        given(aiClient.generate(any(AiPrompt.class), eq(SummaryContent.class))).willReturn(content);
    }

    /** 지금까지 AI에 보낸 설명 요청들. */
    private List<AiPrompt> prompts(int count) {
        ArgumentCaptor<AiPrompt> prompts = ArgumentCaptor.forClass(AiPrompt.class);
        verify(aiClient, times(count)).generate(prompts.capture(), eq(SummaryContent.class));
        return prompts.getAllValues();
    }

    private void changedAt(long policyId, LocalDateTime updatedAt) {
        jdbcClient.sql("UPDATE policy_ai_summaries SET updated_at = :updatedAt WHERE policy_id = :id")
                .param("updatedAt", updatedAt).param("id", policyId).update();
    }

    private void insertTerm(String term, String definition, Long policyId, boolean reviewed) {
        jdbcClient.sql("""
                        INSERT INTO glossary_terms (term, definition, source_name, source_url, policy_id, reviewed)
                        VALUES (:term, :definition, '보건복지부', 'https://www.mohw.go.kr', :policyId, :reviewed)
                        """)
                .param("term", term)
                .param("definition", definition)
                .param("policyId", policyId)
                .param("reviewed", reviewed)
                .update();
    }
}
