package com.example.benefit.domain.comparison.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComparisonApiTest extends ApiTestSupport {

    @Test
    void 정책은_2개에서_4개까지_고를_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("POLICY_SELECTION_OUT_OF_RANGE"));
        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", "1,2,3,4,5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("POLICY_SELECTION_OUT_OF_RANGE"));
    }

    @Test
    void 관심_정책이_아니면_409다() throws Exception {
        long a = insertPolicy("A 지원");
        long b = insertPolicy("B 지원");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(a));

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", a + "," + b))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NOT_IN_FAVORITES"));
    }

    @Test
    void 같은_유형_같은_주기의_정액이면_금액을_비교하고_마감_사실을_알려준다() throws Exception {
        long rent = cashPolicy("청년 월세 지원", 200_000L, "MONTHLY", true, NOW.plusDays(5));
        long allowance = cashPolicy("구직 수당", 500_000L, "MONTHLY", true, null);
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(rent, allowance));
        jdbcClient.sql("""
                        INSERT INTO policy_relations (policy_a_id, policy_b_id, relation_type, relation_status, message)
                        VALUES (:a, :b, 'NOT_ALLOWED', 'ACTIVE', '같은 기간 중복 불가')
                        """)
                .param("a", Math.min(rent, allowance)).param("b", Math.max(rent, allowance)).update();

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", rent + "," + allowance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policies[0].name").value("청년 월세 지원"))
                .andExpect(jsonPath("$.data.rows", hasSize(8)))
                .andExpect(jsonPath("$.data.rows[0].key").value("AMOUNT"))
                .andExpect(jsonPath("$.data.rows[0].values[0].text").value("월 200000원"))
                .andExpect(jsonPath("$.data.rows[0].values[0].structured.value").value(200000))
                .andExpect(jsonPath("$.data.rows[0].values[0].highlight").value(false))
                .andExpect(jsonPath("$.data.rows[0].values[1].highlight").value(true))
                .andExpect(jsonPath("$.data.rows[2].values[0].text").value("원문 확인 필요"))
                .andExpect(jsonPath("$.data.rows[3].values[0].text").value("등록된 소득 기준 없음"))
                .andExpect(jsonPath("$.data.rows[4].key").value("APPLY_PERIOD"))
                .andExpect(jsonPath("$.data.rows[4].values[0].structured.daysLeft").value(5))
                .andExpect(jsonPath("$.data.rows[4].values[0].highlight").value(true))
                .andExpect(jsonPath("$.data.rows[6].key").value("DUPLICATE"))
                .andExpect(jsonPath("$.data.rows[6].values[0].text").value("구직 수당: 중복 불가"))
                .andExpect(jsonPath("$.data.factSentences", contains(
                        "청년 월세 지원은 5일 뒤 신청이 끝나요.",
                        "구직 수당은 청년 월세 지원보다 월 30만 원 더 많아요.")))
                .andExpect(jsonPath("$.data.notices", empty()));
    }

    @Test
    void 주기가_다르거나_최대_금액이면_금액을_비교하지_않고_주의를_준다() throws Exception {
        long monthly = cashPolicy("월 지원", 200_000L, "MONTHLY", true, null);
        long yearly = cashPolicy("연 지원", 1_000_000L, "YEARLY", false, null);
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(monthly, yearly));

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", monthly + "," + yearly))
                .andExpect(jsonPath("$.data.rows[0].values[1].highlight").value(false))
                .andExpect(jsonPath("$.data.factSentences", empty()))
                .andExpect(jsonPath("$.data.notices", contains(
                        "지급 주기(월·연·1회)가 달라 금액을 비교하지 않았어요.",
                        "'최대' 금액은 실제 받는 금액과 다를 수 있어요.")));
    }

    @Test
    void 중복_분석은_수령_신청_관심_순으로_출처를_정하고_중복_불가면_비교를_권한다() throws Exception {
        long receiving = insertPolicy("수령 중 정책");
        long applying = insertPolicy("신청 중 정책");
        long favorite = insertPolicy("관심 정책");
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(
                new TrackedPolicy(applying, PolicyOrigin.APPLYING), new TrackedPolicy(receiving, PolicyOrigin.RECEIVING)));
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(favorite, receiving));
        insertRelation(receiving, favorite, "NOT_ALLOWED", "ACTIVE");
        insertRelation(applying, favorite, "ALLOWED", "PENDING_REVIEW");

        mockMvc.perform(get("/api/v1/me/duplicate-analysis").with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.targets", hasSize(3)))
                .andExpect(jsonPath("$.data.targets[0].name").value("수령 중 정책"))
                .andExpect(jsonPath("$.data.targets[0].origin").value("RECEIVING"))
                .andExpect(jsonPath("$.data.targets[1].origin").value("APPLYING"))
                .andExpect(jsonPath("$.data.targets[2].origin").value("FAVORITE"))
                .andExpect(jsonPath("$.data.pairs", hasSize(3)))
                .andExpect(jsonPath("$.data.pairs[0].relationType").value(nullValue()))
                .andExpect(jsonPath("$.data.pairs[0].message").value("등록된 제한 정보 없음 — 각 공고에서 확인 필요"))
                .andExpect(jsonPath("$.data.pairs[1].policyB.name").value("관심 정책"))
                .andExpect(jsonPath("$.data.pairs[1].relationType").value("NOT_ALLOWED"))
                .andExpect(jsonPath("$.data.pairs[1].evidenceExcerpt").value("근거 원문"))
                .andExpect(jsonPath("$.data.pairs[2].relationType").value(nullValue()))
                .andExpect(jsonPath("$.data.warnings", hasSize(1)))
                .andExpect(jsonPath("$.data.warnings[0].message").value("중복 불가 관계가 있어요. 비교해서 하나를 고르세요."))
                .andExpect(jsonPath("$.data.warnings[0].compareUrl")
                        .value("/api/v1/me/comparisons?policyIds=" + receiving + "," + favorite));
    }

    @Test
    void 중복_분석할_정책이_2개_미만이면_400이다() throws Exception {
        long only = insertPolicy("하나뿐인 정책");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(only));

        mockMvc.perform(get("/api/v1/me/duplicate-analysis").with(member(1L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("NOT_ENOUGH_POLICIES"));
    }

    @Test
    void 정책을_직접_고르면_목록에_없는_정책의_출처는_null이다() throws Exception {
        long a = insertPolicy("A 지원");
        long b = insertPolicy("B 지원");

        mockMvc.perform(get("/api/v1/me/duplicate-analysis").with(member(1L)).param("policyIds", a + "," + b))
                .andExpect(jsonPath("$.data.targets[0].origin").value(nullValue()))
                .andExpect(jsonPath("$.data.pairs", hasSize(1)));
    }

    private long cashPolicy(String name, long amount, String cycle, boolean exact, LocalDateTime applyEnd) {
        long policyId = insertPolicy(name, null, null, applyEnd);
        jdbcClient.sql("""
                        UPDATE policies SET policy_type = 'CASH', amount_value = :amount, amount_cycle = :cycle,
                                            amount_exact = :exact, amount_text = :text
                        WHERE id = :id
                        """)
                .param("amount", amount)
                .param("cycle", cycle)
                .param("exact", exact)
                .param("text", ("MONTHLY".equals(cycle) ? "월 " : "연 ") + (exact ? "" : "최대 ") + amount + "원")
                .param("id", policyId)
                .update();
        return policyId;
    }

    private void insertRelation(long first, long second, String type, String status) {
        jdbcClient.sql("""
                        INSERT INTO policy_relations (policy_a_id, policy_b_id, relation_type, relation_status, message,
                                                      evidence_excerpt, evidence_url, evidence_date)
                        VALUES (:a, :b, :type, :status, NULL, '근거 원문', 'https://www.gov.kr', DATE '2026-11-01')
                        """)
                .param("a", Math.min(first, second))
                .param("b", Math.max(first, second))
                .param("type", type)
                .param("status", status)
                .update();
    }
}
