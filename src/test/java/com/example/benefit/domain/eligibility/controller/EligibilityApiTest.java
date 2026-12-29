package com.example.benefit.domain.eligibility.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.service.EligibilityJobRunner;
import com.example.benefit.domain.eligibility.service.EligibilityJobService;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class EligibilityApiTest extends ApiTestSupport {

    private static final LocalDateTime OPEN_START = LocalDateTime.of(2026, 11, 24, 9, 0);
    private static final LocalDateTime OPEN_END = LocalDateTime.of(2027, 1, 7, 18, 0);
    private static final String KOSAF_URL = "https://www.kosaf.go.kr";

    @Autowired
    EligibilityJobService jobService;

    @Autowired
    EligibilityJobRunner jobRunner;

    // ---- API-029 정책별 조건 판정·근거 ----

    @Test
    void 검수된_규칙이_없으면_공식_공고_확인_필요다() throws Exception {
        long policyId = openPolicy("규칙 없는 정책");
        student(1L);

        eligibility(1L, policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.status").value("NOT_JUDGED"))
                .andExpect(jsonPath("$.data.statusLabel").value("공식 공고 확인 필요"))
                .andExpect(jsonPath("$.data.reasons", empty()))
                .andExpect(jsonPath("$.data.missingFields", empty()))
                .andExpect(jsonPath("$.data.ruleVersion").value(nullValue()))
                .andExpect(jsonPath("$.data.ruleRecheck").value(false))
                .andExpect(jsonPath("$.data.judgedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.disclaimer").value("최종 지원 여부는 담당 기관 심사로 결정됩니다"));
    }

    @Test
    void 모든_조건을_충족하고_신청_기간이면_신청_가능성_높음이다() throws Exception {
        long policyId = openPolicy("청년 월세 지원");
        insertRule(policyId, 1, "AND", "나이", "CORE", "age", "BETWEEN", "19,34", null, "만 19~34세", "APPROVED", 2, false);
        insertRule(policyId, 1, "AND", "거주 지역", "CORE", "sigunguCode", "IN", "11", null, "서울 거주", "APPROVED", 1, false);
        insertRule(policyId, 2, "AND", "소득", "EXTRA", "householdMonthlyIncome", "LTE", "100", "MEDIAN_PERCENT",
                "기준중위소득 100% 이하", "APPROVED", 3, false);
        student(1L);

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("LIKELY"))
                .andExpect(jsonPath("$.data.statusLabel").value("신청 가능성 높음"))
                .andExpect(jsonPath("$.data.reasons", hasSize(4)))
                .andExpect(jsonPath("$.data.reasons[0].conditionName").value("나이"))
                .andExpect(jsonPath("$.data.reasons[0].conditionType").value("CORE"))
                .andExpect(jsonPath("$.data.reasons[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.reasons[0].unknownReason").value(nullValue()))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("만 22세"))
                .andExpect(jsonPath("$.data.reasons[0].sentence").value("[충족] 나이: 만 22세 — 기준 '만 19~34세'"))
                .andExpect(jsonPath("$.data.reasons[1].myValueSummary").value("서울특별시 마포구"))
                .andExpect(jsonPath("$.data.reasons[2].myValueSummary").value("기준중위소득 약 46%"))
                .andExpect(jsonPath("$.data.reasons[3].conditionName").value("신청 기간"))
                .andExpect(jsonPath("$.data.reasons[3].sentence")
                        .value("[충족] 신청 기간: 오늘(2026-12-17) — 기준 '2026-11-24 ~ 2027-01-07'"))
                .andExpect(jsonPath("$.data.missingFields", empty()))
                .andExpect(jsonPath("$.data.ruleVersion").value(3))
                .andExpect(jsonPath("$.data.policyDataUpdatedAt").value(notNullValue()));

        // 결과가 한 건이라도 있으면 전체 판정을 마친 회원으로 다루므로, 첫 결과는 판정 작업만 남긴다
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM user_policy_match WHERE member_id = 1").query(Long.class).single()).isZero();
    }

    @Test
    void 성별과_주거_형태는_코드가_아니라_한국어로_보여준다() throws Exception {
        long policyId = openPolicy("여성 1인 가구 안심 지원");
        insertRule(policyId, 1, "AND", "성별", "CORE", "gender", "EQ", "FEMALE", null, "여성", "APPROVED", 1, false);
        insertRule(policyId, 2, "AND", "주거 형태", "EXTRA", "housingType", "EQ", "MONTHLY_RENT", null, "월세 거주", "APPROVED", 1, false);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("gender", "FEMALE", "housingType", "DORMITORY"))));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.reasons[0].sentence").value("[충족] 성별: 여성 — 기준 '여성'"))
                .andExpect(jsonPath("$.data.reasons[1].sentence").value("[미충족] 주거 형태: 기숙사 — 기준 '월세 거주'"));
    }

    @Test
    void 민감정보에_동의하지_않으면_저장돼_있어도_판정에_쓰지_않는다() throws Exception {
        long policyId = openPolicy("장애인 지원");
        insertRule(policyId, 1, "AND", "장애 여부", "CORE", "disability", "EQ", "true", null, "등록 장애인", "APPROVED", 1, false);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440", Map.of("disability", true))));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("입력 안 함"));

        agree(1L, "SENSITIVE");
        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("LIKELY"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("예"));
    }

    @Test
    void 응답_안_함으로_답한_항목은_다시_묻지_않는다() throws Exception {
        long policyId = openPolicy("소득·주거 기준 정책");
        insertRule(policyId, 1, "AND", "가구 소득", "EXTRA", "householdMonthlyIncome", "LTE", "100", "MEDIAN_PERCENT",
                "기준중위소득 100% 이하", "APPROVED", 1, false);
        insertRule(policyId, 2, "AND", "주거 형태", "EXTRA", "housingType", "EQ", "MONTHLY_RENT", null, "월세 거주", "APPROVED", 1, false);
        insertRule(policyId, 3, "AND", "혼인 상태", "EXTRA", "maritalStatus", "EQ", "SINGLE", null, "미혼", "APPROVED", 1, false);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("housingType", "DECLINED", "maritalStatus", "UNKNOWN"), 2,
                AmountAnswer.of(AmountAnswer.Mode.DECLINED))));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.reasons[*].result", contains("UNKNOWN", "UNKNOWN", "UNKNOWN", "PASS")))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("응답 안 함"))
                .andExpect(jsonPath("$.data.missingFields", contains("maritalStatus")));
    }

    @Test
    void 재학_상태는_학교_종류와_학년을_붙이고_졸업했거나_해당_없으면_학년은_뺀다() throws Exception {
        long policyId = openPolicy("국가장학금 (2027학년도 1학기 1차)");
        insertRule(policyId, 1, "AND", "재학 상태", "CORE", "enrollmentStatus", "IN", "ENROLLED,ON_LEAVE", null,
                "국내 대학 재학생", "APPROVED", 1, false);
        school(2L, "ON_LEAVE", "CYBER_UNIVERSITY", 5);
        school(3L, "GRADUATED", "UNIVERSITY", 4);
        school(4L, "NONE", "UNIVERSITY", 2);
        school(5L, "GRADUATING", "OTHER", 4);

        eligibility(2L, policyId)
                .andExpect(jsonPath("$.data.reasons[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("사이버·방송통신대 5학년 이상 휴학"));
        eligibility(3L, policyId)
                .andExpect(jsonPath("$.data.reasons[0].result").value("FAIL"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("4년제 대학 졸업"));
        eligibility(4L, policyId)
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("해당 없음"));
        eligibility(5L, policyId)
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("4학년 졸업 예정"));
    }

    @Test
    void 학자금_지원구간을_모르면_추가_정보_확인_필요와_보완_필드를_준다() throws Exception {
        long policyId = openPolicy("국가장학금 (2027학년도 1학기 1차)");
        insertRule(policyId, 1, "AND", "재학 상태", "CORE", "enrollmentStatus", "IN", "ENROLLED,ON_LEAVE", null,
                "국내 대학 재학생", "APPROVED", 1, false);
        insertRule(policyId, 2, "AND", "학자금 지원구간", "EXTRA", "kosafBracket", "LTE", "MA", null,
                "학자금 지원구간에 따라 지원 금액 차등", "APPROVED", 1, false);
        student(1L);

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.statusLabel").value("추가 정보 확인 필요"))
                .andExpect(jsonPath("$.data.reasons[0].sentence")
                        .value("[충족] 재학 상태: 4년제 대학 3학년 재학 — 기준 '국내 대학 재학생'"))
                .andExpect(jsonPath("$.data.reasons[0].sourceExcerpt").value("국내 대학 재학생"))
                .andExpect(jsonPath("$.data.reasons[0].sourceUrl").value(KOSAF_URL))
                .andExpect(jsonPath("$.data.reasons[1].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.reasons[1].unknownReason").value("U1_NO_USER_VALUE"))
                .andExpect(jsonPath("$.data.reasons[1].myValueSummary").value("모름"))
                .andExpect(jsonPath("$.data.reasons[1].sentence").value("[확인 필요] 학자금 지원구간: 학자금 지원구간은 "
                        + "한국장학재단이 소득인정액으로 산정해요. 통지받은 구간이 없다면 신청 후 확인할 수 있어요."))
                .andExpect(jsonPath("$.data.missingFields", contains("kosafBracket")));
    }

    @Test
    void 핵심_조건을_못_맞추면_모집_예정이어도_대상_아님이다() throws Exception {
        long policyId = insertPolicy("중장년 재취업 지원", "고용노동부",
                LocalDateTime.of(2027, 1, 10, 9, 0), LocalDateTime.of(2027, 2, 10, 18, 0));
        insertRule(policyId, 1, "AND", "나이", "CORE", "age", "BETWEEN", "35,39", null, "만 35~39세", "APPROVED", 1, false);
        student(1L);

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.data.statusLabel").value("대상 아님"))
                .andExpect(jsonPath("$.data.reasons", hasSize(1)))
                .andExpect(jsonPath("$.data.reasons[0].sentence").value("[미충족] 나이: 만 22세 — 기준 '만 35~39세'"));
    }

    @Test
    void 부가_조건만_못_맞추면_일부_조건_미충족이다() throws Exception {
        long policyId = openPolicy("저소득 청년 지원");
        insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        insertRule(policyId, 2, "AND", "소득", "EXTRA", "householdMonthlyIncome", "LTE", "30", "MEDIAN_PERCENT",
                "기준중위소득 30% 이하", "APPROVED", 1, false);
        student(1L);

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("PARTIAL"))
                .andExpect(jsonPath("$.data.reasons[1].result").value("FAIL"))
                .andExpect(jsonPath("$.data.reasons[1].sentence")
                        .value("[미충족] 소득: 기준중위소득 약 46% — 기준 '기준중위소득 30% 이하'"));
    }

    @Test
    void 신청_시작_전이면_모집_예정이고_마감이_지났으면_신청_기간_종료다() throws Exception {
        long upcoming = insertPolicy("모집 예정 정책", null, LocalDateTime.of(2027, 1, 2, 9, 0), LocalDateTime.of(2027, 1, 30, 18, 0));
        long closed = insertPolicy("마감된 정책", null, LocalDateTime.of(2026, 11, 1, 9, 0), LocalDateTime.of(2026, 12, 1, 18, 0));
        for (long policyId : List.of(upcoming, closed)) {
            insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        }
        student(1L);

        eligibility(1L, upcoming).andExpect(jsonPath("$.data.status").value("UPCOMING"))
                .andExpect(jsonPath("$.data.statusLabel").value("모집 예정"));
        eligibility(1L, closed).andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.reasons", hasSize(1)));
    }

    @Test
    void 시각_없이_날짜만_있는_마감은_그날_끝까지_신청_기간이고_마감_임박으로_센다() throws Exception {
        long endsToday = insertPolicy("오늘 마감", null, OPEN_START, LocalDateTime.of(2026, 12, 17, 0, 0));
        long endedYesterday = insertPolicy("어제 마감", null, OPEN_START, LocalDateTime.of(2026, 12, 16, 0, 0));
        long endedThisMorning = insertPolicy("오늘 아침 마감", null, OPEN_START, LocalDateTime.of(2026, 12, 17, 9, 0));
        for (long policyId : List.of(endsToday, endedYesterday, endedThisMorning)) {
            insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        }
        student(1L);

        eligibility(1L, endsToday).andExpect(jsonPath("$.data.status").value("LIKELY"));
        eligibility(1L, endedYesterday).andExpect(jsonPath("$.data.status").value("CLOSED"));
        eligibility(1L, endedThisMorning).andExpect(jsonPath("$.data.status").value("CLOSED"));
        judgeAll(1L);
        // 아침에 판정했을 때는 열려 있던 정책이 그 뒤에 마감돼도 세지 않는다
        jdbcClient.sql("UPDATE user_policy_match SET status = 'LIKELY' WHERE member_id = 1 AND policy_id = :id")
                .param("id", endedThisMorning).update();
        summary(1L).andExpect(jsonPath("$.data.deadlineSoon").value(1));
    }

    @Test
    void OR_그룹은_하나만_충족해도_충족이고_나머지_빈_값은_근거에_넣지도_묻지도_않는다() throws Exception {
        long policyId = openPolicy("청년 활동 지원");
        insertRule(policyId, 1, "OR", "재학 여부", "CORE", "enrollmentStatus", "EQ", "ENROLLED", null, "대학 재학생", "APPROVED", 1, false);
        insertRule(policyId, 1, "OR", "구직 여부", "CORE", "employmentStatus", "EQ", "SEEKING", null, "구직 중인 청년", "APPROVED", 1, false);
        student(1L);

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("LIKELY"))
                .andExpect(jsonPath("$.data.reasons[*].conditionName", contains("재학 여부", "신청 기간")))
                .andExpect(jsonPath("$.data.reasons[*].result", contains("PASS", "PASS")))
                .andExpect(jsonPath("$.data.missingFields", empty()));
    }

    @Test
    void 소득_구간이_기준선에_걸치거나_기준_종류가_다르거나_기준값이_없으면_판단_불가다() throws Exception {
        long policyId = openPolicy("소득 기준 정책");
        insertRule(policyId, 1, "AND", "가구 소득", "EXTRA", "householdMonthlyIncome", "LTE", "50", "MEDIAN_PERCENT",
                "기준중위소득 50% 이하", "APPROVED", 1, false);
        insertRule(policyId, 2, "AND", "소득인정액", "EXTRA", "recognizedIncome", "LTE", "50", "MEDIAN_PERCENT",
                "소득인정액 기준중위소득 50% 이하", "APPROVED", 1, false);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440", Map.of(), 4,
                AmountAnswer.range(3_000_000L, 4_000_000L))));
        given(memberProfileReader.read(2L)).willReturn(Optional.of(new MemberProfile("11440", Map.of(), 8,
                AmountAnswer.exact(3_000_000L))));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.reasons[0].unknownReason").value("U2_RANGE_BOUNDARY"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("기준중위소득 약 46~62%"))
                .andExpect(jsonPath("$.data.reasons[1].unknownReason").value("U4_BASIS_MISMATCH"))
                .andExpect(jsonPath("$.data.reasons[1].sentence").value(startsWith("[확인 필요] 소득인정액: 이 정책은 소득인정액 기준이라")))
                .andExpect(jsonPath("$.data.missingFields", contains("householdMonthlyIncome", "recognizedIncome")));

        eligibility(2L, policyId)
                .andExpect(jsonPath("$.data.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.reasons[0].unknownReason").value("U5_REFERENCE_MISSING"))
                .andExpect(jsonPath("$.data.missingFields", contains("recognizedIncome")));
    }

    @Test
    void 규칙이_검수_전으로_돌아가면_판정_전으로_바뀌고_변경_이력에는_남기지_않는다() throws Exception {
        long policyId = openPolicy("청년 월세 지원");
        insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        student(1L);
        judgeAll(1L);
        assertThat(savedStatus(1L, policyId)).isEqualTo("LIKELY");

        jdbcClient.sql("UPDATE eligibility_rules SET rule_status = 'DRAFT' WHERE policy_id = :id").param("id", policyId).update();

        eligibility(1L, policyId).andExpect(jsonPath("$.data.status").value("NOT_JUDGED"));
        assertThat(savedStatus(1L, policyId)).isEqualTo("NOT_JUDGED");
        changes(1L).andExpect(jsonPath("$.data.items", empty()));
    }

    @Test
    void 검수_전_규칙은_쓰지_않고_재검수_중인_규칙으로_판정하면_배지를_준다() throws Exception {
        long draftOnly = openPolicy("검수 전 정책");
        insertRule(draftOnly, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "DRAFT", 1, false);
        long recheck = openPolicy("원문 바뀐 정책");
        insertRule(recheck, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 4, true);
        student(1L);

        eligibility(1L, draftOnly).andExpect(jsonPath("$.data.status").value("NOT_JUDGED"));
        eligibility(1L, recheck)
                .andExpect(jsonPath("$.data.status").value("LIKELY"))
                .andExpect(jsonPath("$.data.ruleVersion").value(4))
                .andExpect(jsonPath("$.data.ruleRecheck").value(true));
    }

    @Test
    void 수령_중인_정책과_중복_수혜_제한_관계면_중복_확인_필요와_그_근거를_맨_앞에_준다() throws Exception {
        long policyId = openPolicy("청년 월세 특별지원");
        long receiving = openPolicy("주거급여");
        insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        jdbcClient.sql("""
                        INSERT INTO policy_relations (policy_a_id, policy_b_id, relation_type, relation_status, message)
                        VALUES (:a, :b, 'NOT_ALLOWED', 'ACTIVE', '주거급여 수급자는 중복 지원 불가')
                        """)
                .param("a", Math.min(policyId, receiving))
                .param("b", Math.max(policyId, receiving))
                .update();
        student(1L);
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(receiving, PolicyOrigin.RECEIVING)));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("DUPLICATE_CHECK"))
                .andExpect(jsonPath("$.data.statusLabel").value("중복 수혜 제한 확인 필요"))
                .andExpect(jsonPath("$.data.reasons", hasSize(3)))
                .andExpect(jsonPath("$.data.reasons[0].conditionName").value("중복 수혜"))
                .andExpect(jsonPath("$.data.reasons[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.reasons[0].sentence")
                        .value("[확인 필요] 중복 수혜: 받고 있거나 신청한 정책과 함께 받지 못할 수 있어요. 공식 공고에서 중복 수혜 기준을 확인해 주세요."))
                .andExpect(jsonPath("$.data.missingFields", empty()));
    }

    @Test
    void 이름만_적은_지원도_공고가_제한하면_중복_확인_필요를_준다() throws Exception {
        long policyId = scholarship("희망장학금", "○ 재학생\n○ 타 장학금 중복수혜 불가", "https://example.com/hope");
        long unrelated = scholarship("청년 교통비 지원", "○ 타 기관 교통비 지원과 중복 불가", "https://example.com/bus");
        student(1L);
        given(memberPolicyListReader.receivedNames(1L)).willReturn(List.of("교내 성적장학금"));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("DUPLICATE_CHECK"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("받고 있거나 신청한 정책: 교내 성적장학금"))
                .andExpect(jsonPath("$.data.reasons[0].sourceExcerpt").value("타 장학금 중복수혜 불가"));
        eligibility(1L, unrelated).andExpect(jsonPath("$.data.status").value("LIKELY"));
    }

    @Test
    void 관계가_등록되지_않아도_공고가_받고_있는_지원을_제한하면_중복_확인_필요와_그_문장을_준다() throws Exception {
        long policyId = scholarship("희망장학금", "○ 재학생\n○ 타 장학금 중복수혜 불가", "https://example.com/hope");
        long unrelated = scholarship("청년 교통비 지원", "○ 타 기관 교통비 지원과 중복 불가", "https://example.com/bus");
        long receiving = openPolicy("푸른장학금");
        student(1L);
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(receiving, PolicyOrigin.RECEIVING)));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("DUPLICATE_CHECK"))
                .andExpect(jsonPath("$.data.reasons[0].conditionName").value("중복 수혜"))
                .andExpect(jsonPath("$.data.reasons[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.reasons[0].myValueSummary").value("받고 있거나 신청한 정책: 푸른장학금"))
                .andExpect(jsonPath("$.data.reasons[0].sentence")
                        .value("[확인 필요] 중복 수혜: 받고 있거나 신청한 푸른장학금과 함께 받지 못할 수 있어요. 이 정책 공고에서 중복 수혜 기준을 확인해 주세요."))
                .andExpect(jsonPath("$.data.reasons[0].sourceExcerpt").value("타 장학금 중복수혜 불가"))
                .andExpect(jsonPath("$.data.reasons[0].sourceUrl").value("https://example.com/hope"));
        eligibility(1L, unrelated)
                .andExpect(jsonPath("$.data.status").value("LIKELY"))
                .andExpect(jsonPath("$.data.reasons", hasSize(2)));
    }

    @Test
    void 받고_있는_정책의_공고가_제한해도_중복_확인_필요이고_함께_받을_수_있다고_등록했으면_아니다() throws Exception {
        long policyId = scholarship("희망장학금", "○ 재학생", "https://example.com/hope");
        long receiving = scholarship("푸른장학금", "○ 타 장학금 수혜자 제외", "https://example.com/blue");
        student(1L);
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(receiving, PolicyOrigin.APPLYING)));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("DUPLICATE_CHECK"))
                .andExpect(jsonPath("$.data.reasons[0].sentence")
                        .value("[확인 필요] 중복 수혜: 받고 있거나 신청한 푸른장학금과 함께 받지 못할 수 있어요. 푸른장학금 공고에서 중복 수혜 기준을 확인해 주세요."))
                .andExpect(jsonPath("$.data.reasons[0].sourceExcerpt").value("타 장학금 수혜자 제외"))
                .andExpect(jsonPath("$.data.reasons[0].sourceUrl").value("https://example.com/blue"));

        jdbcClient.sql("""
                        INSERT INTO policy_relations (policy_a_id, policy_b_id, relation_type, relation_status, message)
                        VALUES (:a, :b, 'ALLOWED', 'ACTIVE', '함께 받을 수 있음')
                        """)
                .param("a", Math.min(policyId, receiving))
                .param("b", Math.max(policyId, receiving))
                .update();

        eligibility(1L, policyId).andExpect(jsonPath("$.data.status").value("LIKELY"));
    }

    @Test
    void 대상이_아닌_정책에는_중복_수혜를_확인하라고_하지_않는다() throws Exception {
        long policyId = scholarship("희망장학금", "○ 타 장학금 중복수혜 불가", "https://example.com/hope");
        jdbcClient.sql("UPDATE eligibility_rules SET rule_value = '19', criterion_text = '만 19세 이하' WHERE policy_id = :id")
                .param("id", policyId).update();
        long receiving = openPolicy("푸른장학금");
        student(1L);
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(receiving, PolicyOrigin.RECEIVING)));

        eligibility(1L, policyId)
                .andExpect(jsonPath("$.data.status").value("NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.data.reasons[*].conditionName", contains("나이", "신청 기간")));
    }

    /** 만 34세 이하면 되는 모집 중인 정책 */
    private long scholarship(String name, String target, String sourceUrl) {
        long policyId = openPolicy(name);
        jdbcClient.sql("UPDATE policies SET target_text = :target, source_url = :url WHERE id = :id")
                .param("target", target).param("url", sourceUrl).param("id", policyId).update();
        insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        return policyId;
    }

    @Test
    void 신청_기간이_날짜로_정리되지_않았으면_공고_확인_필요이고_상시면_충족이다() throws Exception {
        long unstructured = insertPolicy("예산 소진형 정책");
        jdbcClient.sql("UPDATE policies SET apply_period_text = '예산 소진 시까지' WHERE id = :id").param("id", unstructured).update();
        long always = insertPolicy("상시 신청 정책");
        jdbcClient.sql("UPDATE policies SET apply_always_open = TRUE WHERE id = :id").param("id", always).update();
        for (long policyId : List.of(unstructured, always)) {
            insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        }
        student(1L);

        eligibility(1L, unstructured)
                .andExpect(jsonPath("$.data.status").value("NOTICE_CHECK"))
                .andExpect(jsonPath("$.data.reasons[1].conditionName").value("신청 기간"))
                .andExpect(jsonPath("$.data.reasons[1].unknownReason").value("U3_UNSTRUCTURED_RULE"))
                .andExpect(jsonPath("$.data.reasons[1].criterionText").value("예산 소진 시까지"))
                .andExpect(jsonPath("$.data.missingFields", empty()));
        eligibility(1L, always)
                .andExpect(jsonPath("$.data.status").value("LIKELY"))
                .andExpect(jsonPath("$.data.reasons[1].criterionText").value("상시 신청"));
    }

    @Test
    void 날짜_없이_마감이라고만_적힌_정책은_신청_기간_종료다() throws Exception {
        Map<String, String> expected = Map.of("마감", "CLOSED", "신청 마감", "CLOSED", "예산 소진 시 마감", "NOTICE_CHECK");
        student(1L);

        for (Map.Entry<String, String> entry : expected.entrySet()) {
            long policyId = insertPolicy("신청 기간이 글로만 있는 정책");
            jdbcClient.sql("UPDATE policies SET apply_period_text = :text WHERE id = :id")
                    .param("text", entry.getKey()).param("id", policyId).update();
            insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);

            eligibility(1L, policyId).andExpect(jsonPath("$.data.status").value(entry.getValue()));
        }
    }

    /** 공고에 글로만 있는 조건은 무엇을 입력해도 풀리지 않는다. 섞어 두면 '정보 더 필요'에 할 일이 없는 정책이 쌓인다. */
    @Test
    void 공고를_봐야_아는_조건만_남으면_추가_정보가_아니라_공고_확인_필요다() throws Exception {
        long noticeOnly = openPolicy("성적 장학금");
        long askable = openPolicy("성적·소득 장학금");
        for (long policyId : List.of(noticeOnly, askable)) {
            insertRule(policyId, 1, "AND", "성적", "EXTRA", "unstructured", "UNSTRUCTURED", null, null, "직전 학기 성적 우수자",
                    "APPROVED", 1, false);
        }
        insertRule(askable, 2, "AND", "학자금 지원구간", "EXTRA", "kosafBracket", "LTE", "MA", null, "지원구간별 차등",
                "APPROVED", 1, false);
        student(1L);
        judgeAll(1L);

        eligibility(1L, noticeOnly)
                .andExpect(jsonPath("$.data.status").value("NOTICE_CHECK"))
                .andExpect(jsonPath("$.data.statusLabel").value("공고 확인 필요"))
                .andExpect(jsonPath("$.data.missingFields", empty()));
        eligibility(1L, askable)
                .andExpect(jsonPath("$.data.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.missingFields", contains("kosafBracket")));
        summary(1L)
                .andExpect(jsonPath("$.data.counts.NOTICE_CHECK").value(1))
                .andExpect(jsonPath("$.data.counts.NEEDS_INFO").value(1))
                .andExpect(jsonPath("$.data.followUpQuestions").value(1));
        mockMvc.perform(get("/api/v1/me/eligibility/policies").param("statuses", "NOTICE_CHECK").with(member(1L)))
                .andExpect(jsonPath("$.data.items[*].policyId", contains((int) noticeOnly)));

        // 답했거나 응답하지 않겠다고 하면 더 물을 것이 없다
        for (String answer : List.of("NA", "DECLINED")) {
            given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440",
                    Map.of("birthYearMonth", "2004-03", "kosafBracket", answer), 4, AmountAnswer.exact(3_000_000L), null,
                    "NA".equals(answer) ? KosafBracket.NA : null)));
            eligibility(1L, askable).andExpect(jsonPath("$.data.status").value("NOTICE_CHECK"));
        }
        // 물을 것이 없어졌을 뿐 판정은 그대로라 '최근 판정이 바뀐 정책'에는 남기지 않는다
        assertThat(savedStatus(1L, askable)).isEqualTo("NOTICE_CHECK");
        changes(1L).andExpect(jsonPath("$.data.items", empty()));
    }

    /** 답한 질문은 '모름'이어도 30일 동안 다시 묻지 않는다. 그동안 추가 정보를 청하면 '정보 더 입력하기'를 눌러도 빈 창이 열린다. */
    @Test
    void 모름으로_답해_지금_물을_것이_없으면_공고_확인_필요였다가_30일_뒤에_다시_묻는다() throws Exception {
        long grant = openPolicy("국가장학금");
        insertRule(grant, 1, "AND", "학자금 지원구간", "EXTRA", "kosafBracket", "LTE", "MA", null, "지원구간별 차등", "APPROVED", 1, false);
        long local = openPolicy("마포구 청년 지원");
        jdbcClient.sql("UPDATE policies SET region_code = '11440' WHERE id = :id").param("id", local).update();
        insertRule(local, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null,
                Map.of("birthYearMonth", "2004-03", "kosafBracket", "UNKNOWN"))));
        judgeAll(1L);
        for (long policyId : List.of(grant, local)) {
            assertThat(savedStatus(1L, policyId)).isEqualTo("NEEDS_INFO");
        }
        summary(1L).andExpect(jsonPath("$.data.followUpQuestions").value(2));

        for (String question : List.of("flup_kosafBracket", "flup_sigunguCode")) {
            jobRunner.run(followUpService.answer(1L, question, new FollowUpAnswerRequest("UNKNOWN")).jobId());
        }

        for (long policyId : List.of(grant, local)) {
            assertThat(savedStatus(1L, policyId)).isEqualTo("NOTICE_CHECK");
            eligibility(1L, policyId)
                    .andExpect(jsonPath("$.data.status").value("NOTICE_CHECK"))
                    .andExpect(jsonPath("$.data.missingFields", empty()));
        }
        summary(1L).andExpect(jsonPath("$.data.followUpQuestions").value(0));
        changes(1L).andExpect(jsonPath("$.data.items", empty()));

        jdbcClient.sql("UPDATE member_followup_answers SET answered_at = :at WHERE member_id = 1").param("at", NOW.minusDays(30)).update();
        judgeAll(1L);
        for (long policyId : List.of(grant, local)) {
            assertThat(savedStatus(1L, policyId)).isEqualTo("NEEDS_INFO");
        }
        summary(1L).andExpect(jsonPath("$.data.followUpQuestions").value(2));
    }

    /** 이 기준을 배포하기 전에 '모름'으로 답해 둔 회원. 저장된 판정을 따로 옮기지 않으므로 매일 재판정이 고쳐야 한다. */
    @Test
    void 물을_것이_없는데_추가_정보를_청하던_예전_판정은_매일_재판정에서_공고_확인_필요가_된다() throws Exception {
        long policyId = openPolicy("국가장학금");
        insertRule(policyId, 1, "AND", "학자금 지원구간", "EXTRA", "kosafBracket", "LTE", "MA", null, "지원구간별 차등", "APPROVED", 1, false);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440", Map.of("birthYearMonth", "2004-03"))));
        judgeAll(1L);
        jdbcClient.sql("""
                INSERT INTO member_followup_answers (member_id, field, resolution, answered_at)
                VALUES (1, 'kosafBracket', 'UNKNOWN', :at)
                """).param("at", NOW.minusDays(3)).update();
        assertThat(savedStatus(1L, policyId)).isEqualTo("NEEDS_INFO");

        jobRunner.run(jobService.start(1L, "DAILY_REFRESH").getJobId());

        assertThat(savedStatus(1L, policyId)).isEqualTo("NOTICE_CHECK");
        changes(1L).andExpect(jsonPath("$.data.items", empty()));
    }

    @Test
    void 없는_정책이면_404다() throws Exception {
        eligibility(1L, 999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
    }

    // ---- API-028 판정 요약·진행 상태 ----

    @Test
    void 상황_입력을_마치지_않았으면_판정하지_않고_결과가_없다고_준다() throws Exception {
        openPolicy("청년 월세 지원");
        student(1L);

        summary(1L)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.job").value(nullValue()))
                .andExpect(jsonPath("$.data.judgedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.counts.LIKELY").value(0));
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM eligibility_jobs").query(Long.class).single()).isZero();
    }

    @Test
    void 처음_조회하면_판정_작업을_시작하고_다시_조회해도_같은_작업을_준다() throws Exception {
        completeOnboarding(1L);
        String jobId = summary(1L)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.job.jobId").value(startsWith("jdg_20261217_")))
                .andExpect(jsonPath("$.data.job.status").value("QUEUED"))
                .andExpect(jsonPath("$.data.job.progress").value(0))
                .andExpect(jsonPath("$.data.counts.LIKELY").value(0))
                .andExpect(jsonPath("$.data.counts.NOT_ELIGIBLE").value(0))
                .andExpect(jsonPath("$.data.counts.NOT_JUDGED").doesNotExist())
                .andExpect(jsonPath("$.data.deadlineSoon").value(0))
                .andExpect(jsonPath("$.data.followUpQuestions").value(0))
                .andExpect(jsonPath("$.data.judgedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.staleSources", empty()))
                .andExpect(jsonPath("$.data.disclaimer").value("최종 지원 여부는 담당 기관 심사로 결정됩니다"))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"jobId\":\"([^\"]+)\".*", "$1");

        summary(1L).andExpect(jsonPath("$.data.job.jobId").value(jobId));
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM eligibility_jobs WHERE member_id = 1").query(Long.class).single()).isOne();
    }

    @Test
    void 판정_작업이_끝나면_상태별_정책_수와_마감_임박_보완_질문_수를_준다() throws Exception {
        long likelySoon = insertPolicy("곧 마감 정책", null, OPEN_START, LocalDateTime.of(2026, 12, 20, 18, 0));
        insertRule(likelySoon, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        long needsInfo = openPolicy("국가장학금");
        insertRule(needsInfo, 1, "AND", "학자금 지원구간", "EXTRA", "kosafBracket", "LTE", "MA", null, "지원구간별 차등", "APPROVED", 1, false);
        long notEligibleSoon = insertPolicy("대상 아닌 곧 마감 정책", null, OPEN_START, LocalDateTime.of(2026, 12, 19, 18, 0));
        insertRule(notEligibleSoon, 1, "AND", "나이", "CORE", "age", "GTE", "40", null, "만 40세 이상", "APPROVED", 1, false);
        openPolicy("규칙 없는 정책");
        student(1L);
        completeOnboarding(1L);

        EligibilityJob job = jobService.start(1L, "ONBOARDING_COMPLETED");
        jobRunner.run(job.getJobId());

        summary(1L)
                .andExpect(jsonPath("$.data.job.jobId").value(job.getJobId()))
                .andExpect(jsonPath("$.data.job.status").value("DONE"))
                .andExpect(jsonPath("$.data.job.progress").value(100))
                .andExpect(jsonPath("$.data.counts.LIKELY").value(1))
                .andExpect(jsonPath("$.data.counts.NEEDS_INFO").value(1))
                .andExpect(jsonPath("$.data.counts.PARTIAL").value(0))
                .andExpect(jsonPath("$.data.counts.NOT_ELIGIBLE").value(1))
                .andExpect(jsonPath("$.data.counts.NOT_JUDGED").doesNotExist())
                .andExpect(jsonPath("$.data.deadlineSoon").value(1))
                .andExpect(jsonPath("$.data.followUpQuestions").value(1))
                .andExpect(jsonPath("$.data.judgedAt").value("2026-12-17T10:00:00+09:00"));

        assertThat(jdbcClient.sql("SELECT processed_count FROM eligibility_jobs WHERE job_id = :jobId")
                .param("jobId", job.getJobId()).query(Integer.class).single()).isEqualTo(4);
        // 규칙 없는 정책도 판정 전(NOT_JUDGED)으로 남긴다
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM user_policy_match WHERE member_id = 1").query(Long.class).single()).isEqualTo(4);
    }

    @Test
    void 수집이_밀린_원천이_있으면_알려준다() throws Exception {
        jdbcClient.sql("""
                UPDATE collection_sources SET source_status = 'STALE', last_success_at = TIMESTAMP '2026-12-15 03:00:00'
                WHERE source = 'GOV24'
                """).update();

        summary(1L)
                .andExpect(jsonPath("$.data.staleSources", hasSize(1)))
                .andExpect(jsonPath("$.data.staleSources[0].source").value("GOV24"))
                .andExpect(jsonPath("$.data.staleSources[0].lastSuccessAt").value("2026-12-15T03:00:00+09:00"));
    }

    @Test
    void 민감정보_동의를_철회하면_재판정_작업을_만든다() throws Exception {
        agree(1L, "TERMS", "PRIVACY_REQUIRED", "SENSITIVE");

        mockMvc.perform(put("/api/v1/me/consents").with(member(1L)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"consents": [{"type": "SENSITIVE", "version": "2026-12-01", "agreed": false}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.effects.reJudgment.jobId").value(startsWith("jdg_20261217_")))
                .andExpect(jsonPath("$.data.effects.reJudgment.status").value("QUEUED"));

        assertThat(jdbcClient.sql("SELECT trigger_reason FROM eligibility_jobs WHERE member_id = 1").query(String.class).single())
                .isEqualTo("SENSITIVE_CONSENT_WITHDRAWN");
    }

    // ---- 판정 변경 이력 ----

    @Test
    void 다시_판정해_상태가_바뀐_정책만_이력에_남긴다() throws Exception {
        long housing = openPolicy("청년 전세보증금 반환보증 보증료 지원");
        insertRule(housing, 1, "AND", "나이", "CORE", "age", "LTE", "25", null, "만 25세 이하", "APPROVED", 1, false);
        long scholarship = openPolicy("국가장학금");
        insertRule(scholarship, 1, "AND", "학자금 지원구간", "EXTRA", "kosafBracket", "LTE", "MA", null, "지원구간별 차등",
                "APPROVED", 1, false);
        openPolicy("규칙 없는 정책");
        student(1L);
        judgeAll(1L);

        // 첫 판정은 바뀐 게 아니라 남기지 않는다
        changes(1L).andExpect(status().isOk()).andExpect(jsonPath("$.data.items", empty()));

        // 만 30세가 되고 학자금 지원구간을 입력했다
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("birthYearMonth", "1996-03", "enrollmentStatus", "ENROLLED", "schoolType", "UNIVERSITY"),
                4, AmountAnswer.exact(3_000_000L), null, KosafBracket.NA)));
        jobRunner.run(jobService.start(1L, "PROFILE_UPDATED").getJobId());

        changes(1L)
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + housing + ")].direction").value(contains("NO_LONGER_MATCHED")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + housing + ")].policyName")
                        .value(contains("청년 전세보증금 반환보증 보증료 지원")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + housing + ")].fromStatus").value(contains("LIKELY")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + housing + ")].toStatusLabel").value(contains("대상 아님")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + housing + ")].reason")
                        .value(contains("[미충족] 나이: 만 30세 — 기준 '만 25세 이하'")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + housing + ")].trigger").value(contains("PROFILE_UPDATED")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + housing + ")].changedAt")
                        .value(contains("2026-12-17T10:00:00+09:00")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + scholarship + ")].direction").value(contains("NEWLY_MATCHED")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + scholarship + ")].fromStatus").value(contains("NEEDS_INFO")))
                .andExpect(jsonPath("$.data.items[?(@.policyId == " + scholarship + ")].reason").value(contains(nullValue())));

        // 바뀐 게 없으면 더 남기지 않고, 다른 회원 이력은 보이지 않는다
        jobRunner.run(jobService.start(1L, "DAILY_REFRESH").getJobId());
        changes(1L).andExpect(jsonPath("$.data.items", hasSize(2)));
        changes(2L).andExpect(jsonPath("$.data.items", empty()));
    }

    @Test
    void 상세_조회로_다시_판정해_바뀌어도_이력에_남긴다() throws Exception {
        long policyId = openPolicy("청년 월세 지원");
        insertRule(policyId, 1, "AND", "나이", "CORE", "age", "LTE", "25", null, "만 25세 이하", "APPROVED", 1, false);
        student(1L);
        judgeAll(1L);

        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("birthYearMonth", "1996-03"), 4, AmountAnswer.exact(3_000_000L))));
        eligibility(1L, policyId).andExpect(jsonPath("$.data.status").value("NOT_ELIGIBLE"));

        assertThat(savedStatus(1L, policyId)).isEqualTo("NOT_ELIGIBLE");
        changes(1L)
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].direction").value("NO_LONGER_MATCHED"))
                .andExpect(jsonPath("$.data.items[0].trigger").value("POLICY_VIEW"));
    }

    @Test
    void 로그인하지_않으면_401이다() throws Exception {
        mockMvc.perform(get("/api/v1/me/eligibility/changes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/eligibility/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/policies/1/eligibility")).andExpect(status().isUnauthorized());
    }

    private ResultActions eligibility(long memberId, long policyId) throws Exception {
        return mockMvc.perform(get("/api/v1/me/policies/{policyId}/eligibility", policyId).with(member(memberId)));
    }

    @Test
    void 판정한_정책을_상태별로_조건_결과와_맞지_않는_이유와_함께_준다() throws Exception {
        long likely = openPolicy("청년 월세 지원");
        insertRule(likely, 1, "AND", "나이", "CORE", "age", "LTE", "34", null, "만 34세 이하", "APPROVED", 1, false);
        insertRule(likely, 2, "AND", "학자금 지원구간", "EXTRA", "kosafBracket", "LTE", "MA", null, "지원구간별 차등", "APPROVED", 1, false);
        long ineligible = openPolicy("중장년 재취업 지원");
        insertRule(ineligible, 1, "AND", "나이", "CORE", "age", "GTE", "40", null, "만 40세 이상", "APPROVED", 1, false);
        openPolicy("규칙 없는 정책");
        student(1L);
        judgeAll(1L);

        mockMvc.perform(get("/api/v1/me/eligibility/policies").with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(2))
                .andExpect(jsonPath("$.data.items[*].policyId", contains((int) likely, (int) ineligible)))
                .andExpect(jsonPath("$.data.items[0].policyName").value("청년 월세 지원"))
                .andExpect(jsonPath("$.data.items[0].status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.items[0].statusLabel").value("추가 정보 확인 필요"))
                .andExpect(jsonPath("$.data.items[0].conditions[*].name", contains("나이", "학자금 지원구간")))
                .andExpect(jsonPath("$.data.items[0].conditions[*].criterion", contains("만 34세 이하", "지원구간별 차등")))
                .andExpect(jsonPath("$.data.items[0].conditions[*].result", contains("PASS", "UNKNOWN")))
                .andExpect(jsonPath("$.data.items[0].reason").value(nullValue()))
                .andExpect(jsonPath("$.data.items[1].status").value("NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.data.items[1].reason").value("만 40세 이상 (입력: 만 22세)"));

        mockMvc.perform(get("/api/v1/me/eligibility/policies").param("statuses", "PARTIAL,NOT_ELIGIBLE").with(member(1L)))
                .andExpect(jsonPath("$.data.items[*].policyId", contains((int) ineligible)));
        mockMvc.perform(get("/api/v1/me/eligibility/policies").param("policyIds", String.valueOf(likely)).with(member(1L)))
                .andExpect(jsonPath("$.data.items[*].policyId", contains((int) likely)));
        mockMvc.perform(get("/api/v1/me/eligibility/policies").param("page", "1").param("size", "1").with(member(1L)))
                .andExpect(jsonPath("$.data.items[*].policyId", contains((int) ineligible)))
                .andExpect(jsonPath("$.meta.page").value(1))
                .andExpect(jsonPath("$.meta.totalPages").value(2));
        mockMvc.perform(get("/api/v1/me/eligibility/policies").param("page", "-1").param("size", "9999").with(member(1L)))
                .andExpect(jsonPath("$.meta.page").value(0))
                .andExpect(jsonPath("$.meta.size").value(50));
        mockMvc.perform(get("/api/v1/me/eligibility/policies").param("statuses", "NOT_JUDGED").with(member(1L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("statuses"));
        mockMvc.perform(get("/api/v1/me/eligibility/policies").with(member(2L)))
                .andExpect(jsonPath("$.data.items", empty()));
    }

    @Test
    void 아주_큰_쪽_번호도_오류가_아니라_빈_목록이다() throws Exception {
        mockMvc.perform(get("/api/v1/me/eligibility/policies").param("page", "2147483647").param("size", "50").with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", empty()));
    }

    private ResultActions changes(long memberId) throws Exception {
        return mockMvc.perform(get("/api/v1/me/eligibility/changes").with(member(memberId)));
    }

    private ResultActions summary(long memberId) throws Exception {
        return mockMvc.perform(get("/api/v1/me/eligibility/summary").with(member(memberId)));
    }

    private void judgeAll(long memberId) {
        completeOnboarding(memberId);
        jobRunner.run(jobService.start(memberId, "ONBOARDING_COMPLETED").getJobId());
    }

    private String savedStatus(long memberId, long policyId) {
        return jdbcClient.sql("SELECT status FROM user_policy_match WHERE member_id = :memberId AND policy_id = :policyId")
                .param("memberId", memberId).param("policyId", policyId).query(String.class).single();
    }

    /** 2026-12-17 기준 신청 기간 중인 정책. */
    private long openPolicy(String name) {
        return insertPolicy(name, null, OPEN_START, OPEN_END);
    }

    /** 만 22세, 서울 마포구, 4년제 재학, 4인 가구 월 300만 원, 학자금 지원구간 모름. */
    private void student(long memberId) {
        given(memberProfileReader.read(memberId)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("birthYearMonth", "2004-03", "enrollmentStatus", "ENROLLED", "schoolType", "UNIVERSITY",
                        "grade", 3, "kosafBracket", "UNKNOWN"),
                4, AmountAnswer.exact(3_000_000L))));
    }

    private void school(long memberId, String enrollmentStatus, String schoolType, int grade) {
        given(memberProfileReader.read(memberId)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("birthYearMonth", "2002-03", "enrollmentStatus", enrollmentStatus, "schoolType", schoolType,
                        "grade", grade),
                4, AmountAnswer.exact(3_000_000L))));
    }

    private void insertRule(long policyId, int groupNo, String logic, String name, String type, String field, String operator,
                            String value, String unit, String criterion, String ruleStatus, int version, boolean recheck) {
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type,
                            profile_field, rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url,
                            rule_status, rule_version, recheck_required)
                        VALUES (:policyId, :groupNo, :logic, :name, :type, :field, :operator, :value, :unit, :criterion,
                            :criterion, :sourceUrl, :ruleStatus, :version, :recheck)
                        """)
                .param("policyId", policyId)
                .param("groupNo", groupNo)
                .param("logic", logic)
                .param("name", name)
                .param("type", type)
                .param("field", field)
                .param("operator", operator)
                .param("value", value)
                .param("unit", unit)
                .param("criterion", criterion)
                .param("sourceUrl", KOSAF_URL)
                .param("ruleStatus", ruleStatus)
                .param("version", version)
                .param("recheck", recheck)
                .update();
    }
}
