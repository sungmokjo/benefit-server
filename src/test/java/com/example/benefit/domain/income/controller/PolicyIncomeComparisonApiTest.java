package com.example.benefit.domain.income.controller;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class PolicyIncomeComparisonApiTest extends ApiTestSupport {

    @Test
    void 기준_종류별로_대조하고_종류가_다르면_판단_불가로_둔다() throws Exception {
        long rent = insertPolicy("청년 월세 지원");
        insertRule(rent, "HOUSEHOLD_MONTHLY", "기준 중위소득 50% 이하", new BigDecimal("50"), null);
        long livelihood = insertPolicy("생계급여");
        insertRule(livelihood, "RECOGNIZED_INCOME", "소득인정액 기준 중위소득 32% 이하", new BigDecimal("32"), null);
        long scholarship = insertPolicy("국가장학금");
        insertRule(scholarship, "KOSAF_BRACKET", "학자금 지원구간 다구간 이하", null, "DA");
        long voucher = insertPolicy("바우처");
        insertRule(voucher, "HEALTH_INSURANCE", "건강보험료 기준 이하", null, null);
        long other = insertPolicy("기타 지원");
        insertRule(other, "UNSPECIFIED", "소득 기준 별도 공고", null, null);
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 4, AmountAnswer.exact(3_200_000))));

        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L))
                        .param("policyIds", rent + "," + livelihood + "," + scholarship + "," + voucher + "," + other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(5)))
                .andExpect(jsonPath("$.data.items[0].basisType").value("HOUSEHOLD_MONTHLY"))
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[0].myValue.display").value("월 320만 원"))
                .andExpect(jsonPath("$.data.items[0].myValue.ratio").value(49.3))
                .andExpect(jsonPath("$.data.items[0].sentence").value("입력하신 월소득이 이 정책 기준(기준중위소득 50% 이하) 안에 있어요."))
                .andExpect(jsonPath("$.data.items[0].sourceExcerpt").value("원문 발췌"))
                .andExpect(jsonPath("$.data.items[1].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.items[1].unknownReason").value("U4_BASIS_MISMATCH"))
                .andExpect(jsonPath("$.data.items[1].sentence").value("이 정책은 소득인정액 기준이라 입력하신 월소득으로는 판단할 수 없어요."))
                .andExpect(jsonPath("$.data.items[1].guide").value("복지로 모의계산으로 소득인정액을 확인해 보세요"))
                .andExpect(jsonPath("$.data.items[2].unknownReason").value("U1_NO_USER_VALUE"))
                .andExpect(jsonPath("$.data.items[3].unknownReason").value("U5_REFERENCE_MISSING"))
                .andExpect(jsonPath("$.data.items[4].unknownReason").value("U3_UNSTRUCTURED_RULE"))
                .andExpect(jsonPath("$.data.items[4].sentence").value("공식 기준 확인 필요"));
    }

    @Test
    void 기준을_넘으면_FAIL이고_구간이_기준선에_걸치면_U2다() throws Exception {
        long strict = insertPolicy("엄격한 정책");
        insertRule(strict, "HOUSEHOLD_MONTHLY", "기준 중위소득 40% 이하", new BigDecimal("40"), null);
        long half = insertPolicy("절반 기준 정책");
        insertRule(half, "HOUSEHOLD_MONTHLY", "기준 중위소득 50% 이하", new BigDecimal("50"), null);
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 4, AmountAnswer.range(3_000_000, 3_500_000))));

        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", strict + "," + half))
                .andExpect(jsonPath("$.data.items[0].result").value("FAIL"))
                .andExpect(jsonPath("$.data.items[0].myValue.display").value("월 300만~350만 원"))
                .andExpect(jsonPath("$.data.items[1].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.items[1].unknownReason").value("U2_RANGE_BOUNDARY"))
                .andExpect(jsonPath("$.data.items[1].sentence").value("입력하신 소득 구간이 기준선(월 3,247,369원)에 걸쳐 있어 판단할 수 없어요."));
    }

    @Test
    void 정책을_고르지_않으면_관심_정책을_대조하고_기준이_없는_정책도_보여준다() throws Exception {
        long noRule = insertPolicy("소득 기준 없는 정책");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(noRule));

        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].criterionText").value("등록된 소득 기준 없음"))
                .andExpect(jsonPath("$.data.items[0].unknownReason").value("U3_UNSTRUCTURED_RULE"))
                .andExpect(jsonPath("$.data.items[0].myValue").value(nullValue()));
    }

    @Test
    void 관심_정책도_없으면_빈_목록이고_없는_정책이면_404다() throws Exception {
        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)))
                .andExpect(jsonPath("$.data.items", empty()));
        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", "999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 입력값으로_대조하면_프로필_대신_그_값과_고른_연도의_기준을_쓴다() throws Exception {
        long rent = insertPolicy("청년 월세 지원");
        insertRule(rent, "HOUSEHOLD_MONTHLY", "기준 중위소득 50% 이하", new BigDecimal("50"), null);
        long scholarship = insertPolicy("국가장학금");
        insertRule(scholarship, "KOSAF_BRACKET", "학자금 지원구간 라구간 이하", null, "RA");
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 1, AmountAnswer.exact(9_000_000))));

        compareWith(1L, """
                {"policyIds": [%d, %d], "householdSize": 4, "monthlyIncome": {"mode": "AMOUNT", "amount": 3200000},
                 "year": 2027, "kosafBracket": "DA"}
                """.formatted(rent, scholarship))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[0].myValue.display").value("월 320만 원"))
                .andExpect(jsonPath("$.data.items[0].myValue.ratio").value(46.2))
                .andExpect(jsonPath("$.data.items[1].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[1].myValue.display").value("학자금 지원구간 다구간"))
                .andExpect(jsonPath("$.data.items[1].myValue.ratio").value(nullValue()));

        // 구간은 가운데 값으로 비율을 보여주되, 기준선에 걸치면 판단하지 않는다
        compareWith(1L, """
                {"policyIds": [%d], "householdSize": 4, "monthlyIncome": {"mode": "RANGE", "min": 3000000, "max": 3500000},
                 "year": 2026}
                """.formatted(rent))
                .andExpect(jsonPath("$.data.items[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.items[0].unknownReason").value("U2_RANGE_BOUNDARY"))
                .andExpect(jsonPath("$.data.items[0].myValue.ratio").value(50.0));

        // 넣지 않은 값은 프로필 값(1인, 900만 원)
        compareWith(1L, """
                {"policyIds": [%d]}
                """.formatted(rent))
                .andExpect(jsonPath("$.data.items[0].result").value("FAIL"));
    }

    @Test
    void 입력한_가구원_수가_범위_밖이면_400() throws Exception {
        long rent = insertPolicy("청년 월세 지원");
        compareWith(1L, """
                {"policyIds": [%d], "householdSize": 11}
                """.formatted(rent))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("householdSize"));
    }

    private ResultActions compareWith(long memberId, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/me/income/policy-comparison").with(member(memberId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void insertRule(long policyId, String basisType, String criterion, BigDecimal ratio, String kosaf) {
        jdbcClient.sql("""
                        INSERT INTO policy_income_rules (policy_id, basis_type, criterion_text, max_ratio_percent, max_kosaf_bracket,
                                                         source_excerpt, source_url, sort_order)
                        VALUES (:policyId, :basisType, :criterion, :ratio, :kosaf, '원문 발췌', 'https://www.gov.kr', 0)
                        """)
                .param("policyId", policyId)
                .param("basisType", basisType)
                .param("criterion", criterion)
                .param("ratio", ratio)
                .param("kosaf", kosaf)
                .update();
    }
}
