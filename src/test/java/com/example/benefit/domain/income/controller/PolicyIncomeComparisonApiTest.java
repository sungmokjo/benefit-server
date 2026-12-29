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
    void 판정_규칙에_있는_소득_기준으로_대조한다() throws Exception {
        long pass = insertPolicy("서울 청년 중개보수 (예시)");
        insertJudgementRule(pass, 1, "AND", "나이", "age", "BETWEEN", "19,39", null, "만 19~39세");
        insertJudgementRule(pass, 2, "AND", "소득", "householdMonthlyIncome", "LTE", "150", "MEDIAN_PERCENT", "가구당 기준 중위소득 150% 이하");
        long fail = insertPolicy("소득 40% 정책 (예시)");
        insertJudgementRule(fail, 1, "AND", "소득", "householdMonthlyIncome", "LTE", "40", "MEDIAN_PERCENT", "기준 중위소득 40% 이하");
        long recognized = insertPolicy("청년 한부모 자립 지원 (예시)");
        insertJudgementRule(recognized, 1, "AND", "소득인정액", "recognizedIncome", "LTE", "65", "MEDIAN_PERCENT", "소득인정액이 기준 중위소득 65% 이하");
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 4, AmountAnswer.exact(3_200_000))));

        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L))
                        .param("policyIds", pass + "," + fail + "," + recognized))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(3)))
                .andExpect(jsonPath("$.data.items[0].basisType").value("HOUSEHOLD_MONTHLY"))
                .andExpect(jsonPath("$.data.items[0].criterionText").value("가구당 기준 중위소득 150% 이하"))
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[0].myValue.display").value("월 320만 원"))
                .andExpect(jsonPath("$.data.items[0].myValue.ratio").value(49.3))
                .andExpect(jsonPath("$.data.items[0].sentence").value("입력하신 월소득이 이 정책 기준(기준중위소득 150% 이하) 안에 있어요."))
                .andExpect(jsonPath("$.data.items[0].sourceExcerpt").value("원문 발췌"))
                .andExpect(jsonPath("$.data.items[0].sourceUrl").value("https://www.gov.kr"))
                .andExpect(jsonPath("$.data.items[1].result").value("FAIL"))
                .andExpect(jsonPath("$.data.items[2].basisType").value("RECOGNIZED_INCOME"))
                .andExpect(jsonPath("$.data.items[2].unknownReason").value("U4_BASIS_MISMATCH"));
    }

    /** 수급자와 차상위계층은 소득인정액이 기준중위소득 50% 이하인 사람이다. 판정과 같은 답을 내야 한다 */
    @Test
    void 소득인정액을_몰라도_수급자나_차상위계층이면_50퍼센트_이상인_기준에_든다() throws Exception {
        long within = insertPolicy("소득인정액 60% 정책 (예시)");
        insertJudgementRule(within, 1, "AND", "소득인정액", "recognizedIncome", "LTE", "60", "MEDIAN_PERCENT", "소득인정액이 기준 중위소득 60% 이하");
        long lower = insertPolicy("소득인정액 32% 정책 (예시)");
        insertJudgementRule(lower, 1, "AND", "소득인정액", "recognizedIncome", "LTE", "32", "MEDIAN_PERCENT", "소득인정액이 기준 중위소득 32% 이하");
        given(memberProfileReader.read(1L)).willReturn(Optional.of(
                new MemberProfile(null, Map.of("welfareStatus", "NEAR_POOR"), 4, AmountAnswer.exact(3_200_000))));

        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", within + "," + lower))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[0].myValue.display").value("차상위계층"))
                .andExpect(jsonPath("$.data.items[0].sentence")
                        .value("답하신 수급 여부로 보면 소득인정액이 이 정책 기준(기준중위소득 60% 이하) 안에 있어요."))
                .andExpect(jsonPath("$.data.items[1].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.items[1].unknownReason").value("U4_BASIS_MISMATCH"));

        given(memberProfileReader.read(1L)).willReturn(Optional.of(
                new MemberProfile(null, Map.of("welfareStatus", "NONE"), 4, AmountAnswer.exact(3_200_000))));
        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", within + ""))
                .andExpect(jsonPath("$.data.items[0].unknownReason").value("U4_BASIS_MISMATCH"));
    }

    @Test
    void 검수된_조건에_소득_기준이_없으면_소득_기준_없음이고_검수_전_규칙은_쓰지_않는다() throws Exception {
        long noLimit = insertPolicy("나이만 보는 정책 (예시)");
        insertJudgementRule(noLimit, 1, "AND", "나이", "age", "GTE", "19", null, "만 19세 이상");
        long draft = insertPolicy("검수 전 정책 (예시)");
        insertJudgementRule(draft, 1, "AND", "소득", "householdMonthlyIncome", "LTE", "150", "MEDIAN_PERCENT", "기준 중위소득 150% 이하");
        jdbcClient.sql("UPDATE eligibility_rules SET rule_status = 'RETIRED' WHERE policy_id = :id").param("id", draft).update();

        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", noLimit + "," + draft))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].criterionText").value("소득 기준 없음"))
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[0].unknownReason").value(nullValue()))
                .andExpect(jsonPath("$.data.items[1].criterionText").value("등록된 소득 기준 없음"))
                .andExpect(jsonPath("$.data.items[1].result").value("UNKNOWN"));
    }

    @Test
    void 비교할_수_없는_소득_조건은_조건_이름과_원문을_보여주고_판단하지_않는다() throws Exception {
        long loan = insertPolicy("햇살론유스 (예시)");
        insertJudgementRule(loan, 1, "AND", "본인 소득", "householdMonthlyIncome", "UNSTRUCTURED", null, null, "연소득이 35백만원 이하인 청년");
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 1, AmountAnswer.exact(1_000_000))));

        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", String.valueOf(loan)))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].basisType").value("UNSPECIFIED"))
                .andExpect(jsonPath("$.data.items[0].basisLabel").value("본인 소득"))
                .andExpect(jsonPath("$.data.items[0].criterionText").value("연소득이 35백만원 이하인 청년"))
                .andExpect(jsonPath("$.data.items[0].unknownReason").value("U3_UNSTRUCTURED_RULE"));
    }

    @Test
    void 기준중위소득_비율로_읽을_수_없는_규칙은_판정처럼_판단하지_않는다() throws Exception {
        long won = insertPolicy("금액 기준 (예시)");
        insertJudgementRule(won, 1, "AND", "소득", "householdMonthlyIncome", "LTE", "3000000", "KRW", "월 300만 원 이하");
        long broken = insertPolicy("값이 잘못된 기준 (예시)");
        insertJudgementRule(broken, 1, "AND", "소득인정액", "recognizedIncome", "LTE", "절반", "MEDIAN_PERCENT", "소득인정액 절반 이하");
        long kosaf = insertPolicy("9구간 기준 (예시)");
        insertJudgementRule(kosaf, 1, "AND", "학자금 지원구간", "kosafBracket", "LTE", "9", null, "학자금 지원 9구간 이하");

        compareWith(1L, """
                {"policyIds": [%d, %d, %d], "householdSize": 1, "monthlyIncome": {"mode": "AMOUNT", "amount": 5000000}, "kosafBracket": "GA"}
                """.formatted(won, broken, kosaf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].unknownReason").value("U3_UNSTRUCTURED_RULE"))
                .andExpect(jsonPath("$.data.items[1].unknownReason").value("U3_UNSTRUCTURED_RULE"))
                .andExpect(jsonPath("$.data.items[2].unknownReason").value("U3_UNSTRUCTURED_RULE"));
    }

    @Test
    void 또는으로_묶인_소득_기준은_다른_조건으로_충족할_수_있으면_미충족으로_두지_않는다() throws Exception {
        long either = insertPolicy("국민취업지원제도 (예시)");
        insertJudgementRule(either, 1, "OR", "나이", "age", "BETWEEN", "15,34", null, "청년은 소득 무관");
        insertJudgementRule(either, 1, "OR", "소득", "householdMonthlyIncome", "LTE", "100", "MEDIAN_PERCENT", "중위소득 100% 이하(청년은 소득 무관)");

        // 청년이면 소득이 높아도 충족
        given(memberProfileReader.read(1L)).willReturn(Optional.of(
                new MemberProfile(null, Map.of("birthYearMonth", "2001-03"), 1, AmountAnswer.exact(9_000_000))));
        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", String.valueOf(either)))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[0].myValue.display").value("월 900만 원"))
                .andExpect(jsonPath("$.data.items[0].sentence").value("소득 대신 '나이' 조건에 맞아 이 소득 기준은 보지 않아도 돼요."));

        // 나이를 모르면 확인 필요
        given(memberProfileReader.read(1L)).willReturn(Optional.of(
                new MemberProfile(null, Map.of(), 1, AmountAnswer.exact(9_000_000))));
        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", String.valueOf(either)))
                .andExpect(jsonPath("$.data.items[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.items[0].unknownReason").value("U1_NO_USER_VALUE"))
                .andExpect(jsonPath("$.data.items[0].sentence").value("소득은 이 기준에 맞지 않지만 '나이' 조건으로 충족할 수 있어 확인이 필요해요."));

        // 둘 다 못 맞추면 미충족
        given(memberProfileReader.read(1L)).willReturn(Optional.of(
                new MemberProfile(null, Map.of("birthYearMonth", "1980-03"), 1, AmountAnswer.exact(9_000_000))));
        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", String.valueOf(either)))
                .andExpect(jsonPath("$.data.items[0].result").value("FAIL"));
    }

    @Test
    void 판정_규칙도_입력한_값과_연도로_대조하되_규칙에_적힌_연도가_먼저다() throws Exception {
        long anyYear = insertPolicy("연도 없는 기준 (예시)");
        insertJudgementRule(anyYear, 1, "AND", "소득", "householdMonthlyIncome", "LTE", "50", "MEDIAN_PERCENT", "기준 중위소득 50% 이하");
        long fixedYear = insertPolicy("2026년 기준 (예시)");
        insertJudgementRule(fixedYear, 1, "AND", "소득", "householdMonthlyIncome", "LTE", "50", "MEDIAN_PERCENT_2026", "2026년 기준 중위소득 50% 이하");
        long small = insertPolicy("소득 또는 1인 가구 (예시)");
        insertJudgementRule(small, 1, "OR", "소득", "householdMonthlyIncome", "LTE", "10", "MEDIAN_PERCENT", "기준 중위소득 10% 이하");
        insertJudgementRule(small, 1, "OR", "가구원 수", "householdSize", "EQ", "4", null, "4인 가구");
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 1, AmountAnswer.exact(9_000_000))));

        compareWith(1L, """
                {"policyIds": [%d, %d, %d], "householdSize": 4, "monthlyIncome": {"mode": "AMOUNT", "amount": 3200000}, "year": 2027}
                """.formatted(anyYear, fixedYear, small))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[0].myValue.ratio").value(46.2))
                .andExpect(jsonPath("$.data.items[1].myValue.ratio").value(49.3))
                .andExpect(jsonPath("$.data.items[2].result").value("PASS"));
    }

    @Test
    void 학자금_지원구간_기준은_이하와_범위를_모두_대조한다() throws Exception {
        long upTo = insertPolicy("다구간 이하 (예시)");
        insertJudgementRule(upTo, 1, "AND", "학자금 지원구간", "kosafBracket", "LTE", "DA", null, "학자금 지원구간 다구간 이하");
        long range = insertPolicy("다~라구간 (예시)");
        insertJudgementRule(range, 1, "AND", "학자금 지원구간", "kosafBracket", "BETWEEN", "DA,RA", null, "학자금 지원구간 다~라구간");
        String body = """
                {"policyIds": [%d, %d], "kosafBracket": "%s"}
                """;

        compareWith(1L, body.formatted(upTo, range, "NA"))
                .andExpect(jsonPath("$.data.items[0].basisType").value("KOSAF_BRACKET"))
                .andExpect(jsonPath("$.data.items[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.items[1].result").value("FAIL"))
                .andExpect(jsonPath("$.data.items[1].myValue.display").value("학자금 지원구간 나구간"));
        compareWith(1L, body.formatted(upTo, range, "RA"))
                .andExpect(jsonPath("$.data.items[0].result").value("FAIL"))
                .andExpect(jsonPath("$.data.items[1].result").value("PASS"));
        mockMvc.perform(get("/api/v1/me/income/policy-comparison").with(member(1L)).param("policyIds", String.valueOf(range)))
                .andExpect(jsonPath("$.data.items[0].unknownReason").value("U1_NO_USER_VALUE"));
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

    private void insertJudgementRule(long policyId, int groupNo, String logic, String name, String field, String operator,
                                     String value, String unit, String criterion) {
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type, profile_field,
                                                       rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url, rule_status)
                        VALUES (:policyId, :groupNo, :logic, :name, 'CORE', :field, :operator, :value, :unit, :criterion,
                                '원문 발췌', 'https://www.gov.kr', 'APPROVED')
                        """)
                .param("policyId", policyId).param("groupNo", groupNo).param("logic", logic).param("name", name)
                .param("field", field).param("operator", operator).param("value", value).param("unit", unit)
                .param("criterion", criterion)
                .update();
    }
}
