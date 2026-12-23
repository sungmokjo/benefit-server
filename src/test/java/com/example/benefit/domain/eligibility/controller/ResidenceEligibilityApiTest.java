package com.example.benefit.domain.eligibility.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.service.EligibilityJobRunner;
import com.example.benefit.domain.eligibility.service.EligibilityJobService;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** 정책 대상 지역(policies.region_code)과 내 거주지로 보는 거주 지역 조건(API-029). */
class ResidenceEligibilityApiTest extends ApiTestSupport {

    private static final LocalDateTime OPEN_START = LocalDateTime.of(2026, 11, 24, 9, 0);
    private static final LocalDateTime OPEN_END = LocalDateTime.of(2027, 1, 7, 18, 0);

    @Autowired
    EligibilityJobService jobService;

    @Autowired
    EligibilityJobRunner jobRunner;

    @Test
    void 검수된_규칙이_없어도_다른_지역_정책이면_대상_아님이고_판정_작업이_결과를_남긴다() throws Exception {
        long policyId = regionalPolicy("경기도 청년 월세 지원", "41");
        resident(1L, "11440");

        eligibility(1L, policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(MatchStatus.NOT_ELIGIBLE.name()))
                .andExpect(jsonPath("$.data.reasons", hasSize(2)))
                .andExpect(jsonPath("$.data.reasons[0].conditionName").value("거주 지역"))
                .andExpect(jsonPath("$.data.reasons[0].conditionType").value("CORE"))
                .andExpect(jsonPath("$.data.reasons[0].result").value("FAIL"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("서울특별시 마포구"))
                .andExpect(jsonPath("$.data.reasons[0].criterionText").value("경기도 거주"))
                .andExpect(jsonPath("$.data.reasons[0].sentence")
                        .value("[미충족] 거주 지역: 서울특별시 마포구 — 기준 '경기도 거주'"))
                .andExpect(jsonPath("$.data.reasons[1].conditionName").value("신청 기간"))
                .andExpect(jsonPath("$.data.missingFields", empty()))
                .andExpect(jsonPath("$.data.ruleVersion").value(nullValue()));

        completeOnboarding(1L);
        jobRunner.run(jobService.start(1L, "ONBOARDING_COMPLETED").getJobId());
        assertThat(jdbcClient.sql("SELECT status FROM user_policy_match WHERE member_id = 1 AND policy_id = :policyId")
                .param("policyId", policyId).query(String.class).single()).isEqualTo(MatchStatus.NOT_ELIGIBLE.name());
    }

    @Test
    void 대상_지역_전체가_있으면_검색용_지역_코드보다_먼저_본다() throws Exception {
        long gwangju = regionalPolicy("광주 청년 수당", "12");
        long mapoAndJeju = regionalPolicy("마포·제주 청년 교류", null);
        regionCodes(gwangju, "12210,12240,12270,12300,12330");
        regionCodes(mapoAndJeju, "11440,50");
        resident(1L, "12110");

        eligibility(1L, gwangju)
                .andExpect(jsonPath("$.data.status").value(MatchStatus.NOT_ELIGIBLE.name()))
                .andExpect(jsonPath("$.data.reasons[0].sentence").value(
                        "[미충족] 거주 지역: 전남광주통합특별시 목포시 — 기준 '전남광주통합특별시 동구·서구·남구·북구·광산구 거주'"));
        eligibility(1L, mapoAndJeju)
                .andExpect(jsonPath("$.data.status").value(MatchStatus.NOT_ELIGIBLE.name()))
                .andExpect(jsonPath("$.data.reasons[0].criterionText").value("서울특별시 마포구, 제주특별자치도 거주"));
    }

    @Test
    void 지역이_맞는_것만으로는_판정하지_않는다() throws Exception {
        long policyId = regionalPolicy("서울 청년 수당", "11");
        resident(1L, "11440");

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value(MatchStatus.NOT_JUDGED.name()))
                .andExpect(jsonPath("$.data.reasons", empty()));
    }

    @Test
    void 시도까지만_입력해_시군구_정책을_가를_수_없으면_거주지를_묻는다() throws Exception {
        long policyId = regionalPolicy("마포 청년 공간", "11440");
        insertRule(policyId, "나이", "age", "BETWEEN", "19,34", "만 19~34세");
        resident(1L, "11");

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value(MatchStatus.NEEDS_INFO.name()))
                .andExpect(jsonPath("$.data.reasons", hasSize(3)))
                .andExpect(jsonPath("$.data.reasons[0].conditionName").value("거주 지역"))
                .andExpect(jsonPath("$.data.reasons[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.reasons[0].unknownReason").value("U1_NO_USER_VALUE"))
                .andExpect(jsonPath("$.data.reasons[0].sentence").value(
                        "[확인 필요] 거주 지역: 서울특별시 마포구만 대상이에요. 사는 시·군·구를 자세히 입력하면 다시 확인해요."))
                .andExpect(jsonPath("$.data.reasons[1].conditionName").value("나이"))
                .andExpect(jsonPath("$.data.reasons[1].result").value("PASS"))
                .andExpect(jsonPath("$.data.missingFields", contains("sigunguCode")))
                .andExpect(jsonPath("$.data.ruleVersion").value(1));
    }

    @Test
    void 지역_목록의_옛_강원_코드로_입력해도_강원_정책에_맞는다() throws Exception {
        long policyId = regionalPolicy("춘천 청년 장학금", "51");
        insertRule(policyId, "나이", "age", "BETWEEN", "19,34", "만 19~34세");
        resident(1L, "42");

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value(MatchStatus.LIKELY.name()))
                .andExpect(jsonPath("$.data.reasons[0].sentence")
                        .value("[충족] 거주 지역: 강원특별자치도 — 기준 '강원특별자치도 거주'"));
    }

    @Test
    void 검수된_거주지_규칙이_있으면_그_규칙으로만_본다() throws Exception {
        long policyId = regionalPolicy("경기 청년 통장", "41");
        insertRule(policyId, "거주 지역", "sigunguCode", "IN", "11,41", "서울·경기 거주");
        resident(1L, "11440");

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value(MatchStatus.LIKELY.name()))
                .andExpect(jsonPath("$.data.reasons", hasSize(2)))
                .andExpect(jsonPath("$.data.reasons[0].criterionText").value("서울·경기 거주"))
                .andExpect(jsonPath("$.data.reasons[0].result").value("PASS"));
    }

    private ResultActions eligibility(long memberId, long policyId) throws Exception {
        return mockMvc.perform(get("/api/v1/me/policies/{policyId}/eligibility", policyId).with(member(memberId)));
    }

    /** 2026-12-17 기준 신청 기간 중이고 대상 지역이 있는 정책. */
    private long regionalPolicy(String name, String regionCode) {
        long policyId = insertPolicy(name, null, OPEN_START, OPEN_END);
        jdbcClient.sql("UPDATE policies SET region_code = :regionCode WHERE id = :policyId")
                .param("regionCode", regionCode)
                .param("policyId", policyId)
                .update();
        return policyId;
    }

    private void regionCodes(long policyId, String regionCodes) {
        jdbcClient.sql("UPDATE policies SET region_codes = :regionCodes WHERE id = :policyId")
                .param("regionCodes", regionCodes)
                .param("policyId", policyId)
                .update();
    }

    /** 만 22세, 거주지는 지역 목록(API-014) 코드. */
    private void resident(long memberId, String regionCode) {
        given(memberProfileReader.read(memberId))
                .willReturn(Optional.of(new MemberProfile(regionCode, Map.of("birthYearMonth", "2004-03"))));
    }

    private void insertRule(long policyId, String name, String field, String operator, String value, String criterion) {
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type,
                            profile_field, rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url,
                            rule_status, rule_version, recheck_required)
                        VALUES (:policyId, 1, 'AND', :name, 'CORE', :field, :operator, :value, NULL, :criterion,
                            :criterion, :sourceUrl, 'APPROVED', 1, FALSE)
                        """)
                .param("policyId", policyId)
                .param("name", name)
                .param("field", field)
                .param("operator", operator)
                .param("value", value)
                .param("criterion", criterion)
                .param("sourceUrl", "https://www.gov.kr/portal/rcvfvrSvc/dtlEx/0001")
                .update();
    }
}
