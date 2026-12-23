package com.example.benefit.benefit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

/** 정책 상세(API-035)가 수집해 둔 원문·출처와 회원의 판정·관심 여부를 주는지 본다. */
class PolicyDetailContentTest extends ApiTestSupport {

    private static final long MEMBER = 7L;

    @Test
    void 원문의_대상과_기준과_내용을_설명으로_주고_출처와_분야를_준다() throws Exception {
        long policyId = collected("만성질환자\n", "중위소득 50% 이하", "본인부담금 차액 지원");

        mockMvc.perform(get("/api/v1/policies/{policyId}", policyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description")
                        .value("[지원 대상]\n만성질환자\n\n[선정 기준]\n중위소득 50% 이하\n\n[지원 내용]\n본인부담금 차액 지원"))
                .andExpect(jsonPath("$.data.card.category").value("HEALTH"))
                .andExpect(jsonPath("$.data.card.source.sourceName").value("정부24 공공서비스(혜택) 정보"))
                .andExpect(jsonPath("$.data.card.source.sourceModifiedAt").value("2026-08-11"))
                .andExpect(jsonPath("$.data.card.isFavorite").value(false))
                .andExpect(jsonPath("$.data.card.status").doesNotExist());
    }

    @Test
    void 없는_원문은_제목도_빼고_모두_없으면_설명을_뺀다() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{policyId}", collected(null, " ", "월 20만원")))
                .andExpect(jsonPath("$.data.description").value("[지원 내용]\n월 20만원"));
        mockMvc.perform(get("/api/v1/policies/{policyId}", collected(null, null, null)))
                .andExpect(jsonPath("$.data.description").doesNotExist());
    }

    @Test
    void 로그인하면_내_판정과_관심_여부를_주고_남의_것은_주지_않는다() throws Exception {
        long policyId = collected("만성질환자", null, null);
        jdbcClient.sql("INSERT INTO favorites (member_id, policy_id, policy_name, saved_at) VALUES (?, ?, '정책', CURRENT_TIMESTAMP)")
                .params(MEMBER, policyId).update();
        jdbcClient.sql("INSERT INTO user_policy_match (member_id, policy_id, status, reasons_json, rule_recheck, judged_at) VALUES (?, ?, 'NEEDS_INFO', '', FALSE, CURRENT_TIMESTAMP)")
                .params(MEMBER, policyId).update();

        mockMvc.perform(get("/api/v1/policies/{policyId}", policyId).with(member(MEMBER)))
                .andExpect(jsonPath("$.data.card.isFavorite").value(true))
                .andExpect(jsonPath("$.data.card.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.card.statusLabel").isNotEmpty());
        mockMvc.perform(get("/api/v1/policies/{policyId}", policyId).with(member(MEMBER + 1)))
                .andExpect(jsonPath("$.data.card.isFavorite").value(false))
                .andExpect(jsonPath("$.data.card.status").doesNotExist());
    }

    @Test
    void 여러_문의처는_쉼표로_잇는다() throws Exception {
        long policyId = collected(null, null, null);
        jdbcClient.sql("UPDATE policies SET contact_text = '복지상담센터/129||건강보험공단/1577-1000' WHERE id = ?")
                .param(policyId).update();

        mockMvc.perform(get("/api/v1/policies/{policyId}/application-guide", policyId))
                .andExpect(jsonPath("$.data.agency.contact").value("복지상담센터/129, 건강보험공단/1577-1000"));
    }

    private long collected(String target, String criteria, String support) {
        long policyId = insertPolicyWithTexts("차상위 본인부담 경감대상자 지원", target, support, null);
        jdbcClient.sql("""
                        UPDATE policies SET selection_criteria = :criteria, source = 'GOV24', category = 'HEALTH',
                               source_policy_id = :sourcePolicyId, source_modified_at = '2026-08-11 09:07:47' WHERE id = :id
                        """)
                .param("criteria", criteria).param("sourcePolicyId", "S" + policyId).param("id", policyId)
                .update();
        return policyId;
    }
}
