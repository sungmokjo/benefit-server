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
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ComparisonApiTest extends ApiTestSupport {

    @Test
    void 정책은_1개에서_4개까지_고를_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("POLICY_SELECTION_OUT_OF_RANGE"));
        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", "1,2,3,4,5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("POLICY_SELECTION_OUT_OF_RANGE"));
    }

    @Test
    void 정책_하나만_담아도_비교표를_준다() throws Exception {
        long only = insertPolicy("하나뿐인 정책");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(only));

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", String.valueOf(only)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policies", hasSize(1)))
                .andExpect(jsonPath("$.data.rows", hasSize(8)))
                .andExpect(jsonPath("$.data.rows[0].values", hasSize(1)));
    }

    @Test
    void 시각_없이_날짜만_있는_마감은_그날_끝까지로_본다() throws Exception {
        long endsToday = cashPolicy("오늘 마감 정책", 200_000L, "MONTHLY", true, LocalDateTime.of(2026, 12, 17, 0, 0));
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(endsToday));

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", String.valueOf(endsToday)))
                .andExpect(jsonPath("$.data.rows[4].values[0].text").value("~ 2026.12.17(목)"))
                .andExpect(jsonPath("$.data.rows[4].values[0].structured.endAt").value("2026-12-17T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.rows[4].values[0].structured.daysLeft").value(0))
                .andExpect(jsonPath("$.data.factSentences", contains("오늘 마감 정책은 오늘 신청이 끝나요.")));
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
                .andExpect(jsonPath("$.data.policies[0].status").value("NOT_JUDGED"))
                .andExpect(jsonPath("$.data.policies[0].statusLabel").value("공식 공고 확인 필요"))
                .andExpect(jsonPath("$.data.rows", hasSize(8)))
                .andExpect(jsonPath("$.data.rows[*].item", contains("AMOUNT", "SUPPORT_PERIOD", "ELIGIBILITY", "INCOME_CONDITION",
                        "APPLY_PERIOD", "DOCUMENTS", "DUPLICATE", "APPLY_METHOD")))
                .andExpect(jsonPath("$.data.rows[*].label", contains("지원 금액", "지원 기간", "지원 자격", "소득 기준",
                        "신청 기간", "필요 서류", "중복 수혜", "신청 방법")))
                .andExpect(jsonPath("$.data.rows[0].values[0].text").value("월 200000원"))
                .andExpect(jsonPath("$.data.rows[0].values[0].structured.value").value(200000))
                .andExpect(jsonPath("$.data.rows[0].values[0].highlight").value(false))
                .andExpect(jsonPath("$.data.rows[0].values[0].result").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[0].values[1].highlight").value(true))
                .andExpect(jsonPath("$.data.rows[4].values[0].text").value("~ 2026.12.22(화) 10:00"))
                .andExpect(jsonPath("$.data.rows[4].values[0].structured.daysLeft").value(5))
                .andExpect(jsonPath("$.data.rows[4].values[0].highlight").value(true))
                .andExpect(jsonPath("$.data.rows[4].values[1].text").value("모집 공고 확인 필요"))
                .andExpect(jsonPath("$.data.rows[2].values[0].text").value("원문 확인 필요"))
                .andExpect(jsonPath("$.data.rows[2].values[0].result").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[3].values[0].text").value("원문 확인 필요"))
                .andExpect(jsonPath("$.data.rows[3].values[0].result").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[6].values[0].text").value("구직 수당과 중복 불가"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.rows[6].values[0].highlight").value(true))
                .andExpect(jsonPath("$.data.factSentences", contains(
                        "청년 월세 지원은 5일 뒤 신청이 끝나요.",
                        "구직 수당은 청년 월세 지원보다 월 30만 원 더 많아요.")))
                .andExpect(jsonPath("$.data.notices", empty()));
    }

    @Test
    void 소득_중복_칸에_내_상황_기준_결과를_붙이고_열_머리에_판정_상태를_준다() throws Exception {
        long rent = insertPolicy("청년 월세 지원", "서울특별시", NOW.minusDays(10), NOW.plusDays(20));
        long scholarship = insertPolicy("국가장학금", "한국장학재단", NOW.minusDays(10), NOW.plusDays(20));
        jdbcClient.sql("UPDATE policies SET target_text = :target, support_period_text = :period WHERE id = :id")
                .param("target", "서울에 사는 만 19~34세 무주택 청년")
                .param("period", "12개월")
                .param("id", rent)
                .update();
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(rent, scholarship));
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null,
                Map.of("birthYearMonth", "2004-03", "enrollmentStatus", "ENROLLED"), 4, AmountAnswer.exact(3_200_000))));
        insertApprovedRule(rent, "나이", "age", "BETWEEN", "19,34", "만 19~34세");
        insertApprovedRule(scholarship, "재학 상태", "enrollmentStatus", "IN", "ENROLLED,ON_LEAVE", "대학 재학 또는 휴학");
        insertIncomeRule(rent, "HOUSEHOLD_MONTHLY", "기준중위소득 150% 이하", new BigDecimal("150"), null);
        insertIncomeRule(scholarship, "KOSAF_BRACKET", "학자금 지원구간 기준 이하", null, "MA");
        insertPolicyDocument(rent, documentId("주민등록등본"), "REQUIRED", 1);
        insertPolicyDocument(rent, documentId("통장 사본"), "REQUIRED", 2);
        insertPolicyDocument(scholarship, documentId("주민등록등본"), "REQUIRED", 1);
        insertPolicyDocument(scholarship, documentId("통장 사본"), "CONDITIONAL", 2);
        insertRelation(rent, scholarship, "ALLOWED", "ACTIVE");

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", rent + "," + scholarship))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policies[0].organization").value("서울특별시"))
                .andExpect(jsonPath("$.data.policies[0].status").value("LIKELY"))
                .andExpect(jsonPath("$.data.policies[0].statusLabel").value("신청 가능성 높음"))
                .andExpect(jsonPath("$.data.policies[1].organization").value("한국장학재단"))
                .andExpect(jsonPath("$.data.rows[1].values[0].text").value("12개월"))
                .andExpect(jsonPath("$.data.rows[1].values[1].text").value("원문 확인 필요"))
                .andExpect(jsonPath("$.data.rows[2].values[0].text").value("서울에 사는 만 19~34세 무주택 청년"))
                .andExpect(jsonPath("$.data.rows[2].values[0].result").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[2].values[1].text").value("원문 확인 필요"))
                .andExpect(jsonPath("$.data.rows[3].values[0].text").value("기준중위소득 150% 이하"))
                .andExpect(jsonPath("$.data.rows[3].values[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.rows[3].values[1].text").value("학자금 지원구간 기준 이하"))
                .andExpect(jsonPath("$.data.rows[3].values[1].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.rows[5].values[0].text").value("2종 (주민등록등본 등)"))
                .andExpect(jsonPath("$.data.rows[5].values[1].text").value("1~2종"))
                .andExpect(jsonPath("$.data.rows[6].values[0].text").value("국가장학금과 함께 받을 수 있음"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[6].values[1].text").value("청년 월세 지원과 함께 받을 수 있음"));
    }

    @Test
    void 원문에_서류가_더_적혀_있으면_종수에_세지_않고_그_밖의_서류로_붙인다() throws Exception {
        long both = insertPolicy("서류를 나눈 정책 (예시)");
        long othersOnly = insertPolicy("마스터에 없는 서류만 있는 정책 (예시)");
        long optionalAndOthers = insertPolicy("선택 서류와 마스터에 없는 서류가 있는 정책 (예시)");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(both, othersOnly, optionalAndOthers));
        insertPolicyDocument(both, documentId("주민등록등본"), "REQUIRED", 1);
        insertPolicyDocument(both, documentId("통장 사본"), "REQUIRED", 2);
        insertPolicyDocument(both, documentId("그 밖의 서류"), "CONDITIONAL", 3);
        insertPolicyDocument(othersOnly, documentId("그 밖의 서류"), "CONDITIONAL", 1);
        insertPolicyDocument(optionalAndOthers, documentId("통장 사본"), "OPTIONAL", 1);
        insertPolicyDocument(optionalAndOthers, documentId("그 밖의 서류"), "CONDITIONAL", 2);

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L))
                        .param("policyIds", both + "," + othersOnly + "," + optionalAndOthers))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[5].item").value("DOCUMENTS"))
                .andExpect(jsonPath("$.data.rows[5].values[0].text").value("2종 (주민등록등본 등) + 그 밖의 서류"))
                .andExpect(jsonPath("$.data.rows[5].values[0].structured.conditionalCount").value(0))
                .andExpect(jsonPath("$.data.rows[5].values[0].structured.totalCount").value(2))
                .andExpect(jsonPath("$.data.rows[5].values[1].text").value("원문 확인 필요"))
                .andExpect(jsonPath("$.data.rows[5].values[1].structured").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[5].values[2].text").value("원문 확인 필요"));
    }

    @Test
    void 소득_기준이_등록되지_않은_정책은_검수된_조건으로_소득_칸을_채우고_신청_사이트_이름을_붙인다() throws Exception {
        long reviewed = insertPolicy("검수된 정책 (예시)");
        long incomeCondition = insertPolicy("소득 조건 정책 (예시)");
        long unreviewed = insertPolicy("검수 전 정책 (예시)");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(reviewed, incomeCondition, unreviewed));
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null,
                Map.of("birthYearMonth", "2004-03"), 4, AmountAnswer.exact(3_200_000))));
        insertApprovedRule(reviewed, "나이", "age", "BETWEEN", "19,34", "만 19~34세");
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type,
                            profile_field, rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url,
                            rule_status, rule_version, recheck_required)
                        VALUES (:policyId, 1, 'AND', '소득', 'CORE', 'householdMonthlyIncome', 'LTE', '150', 'MEDIAN_PERCENT',
                            '기준중위소득 150% 이하', '원문', 'https://www.gov.kr', 'APPROVED', 1, FALSE)
                        """)
                .param("policyId", incomeCondition)
                .update();
        insertGuide(reviewed, true, false, "https://www.bokjiro.go.kr/ssis-tbu/index.do");
        insertGuide(incomeCondition, true, true, "https://housing.seoul.go.kr/site/main/home");
        insertGuide(unreviewed, true, false, "https://www.example.go.kr/apply");

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L))
                        .param("policyIds", reviewed + "," + incomeCondition + "," + unreviewed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[3].values[0].text").value("소득 기준 없음"))
                .andExpect(jsonPath("$.data.rows[3].values[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.rows[3].values[1].text").value("기준중위소득 150% 이하"))
                .andExpect(jsonPath("$.data.rows[3].values[1].result").value("PASS"))
                .andExpect(jsonPath("$.data.rows[3].values[2].text").value("원문 확인 필요"))
                .andExpect(jsonPath("$.data.rows[3].values[2].result").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[7].values[0].text").value("복지로 온라인"))
                .andExpect(jsonPath("$.data.rows[7].values[0].structured.siteName").value("복지로"))
                .andExpect(jsonPath("$.data.rows[7].values[1].text").value("서울주거포털 온라인·방문"))
                .andExpect(jsonPath("$.data.rows[7].values[2].text").value("온라인"))
                .andExpect(jsonPath("$.data.rows[7].values[2].structured.siteName").value(nullValue()));
    }

    @Test
    void 신청_방법은_등록된_안내가_없으면_수집한_원문이나_신청_링크로_채운다() throws Exception {
        long collected = insertPolicy("수집한 정책 (예시)");
        long linkOnly = insertPolicy("링크만 수집한 정책 (예시)");
        long registered = insertPolicy("안내를 등록한 정책 (예시)");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(collected, linkOnly, registered));
        collectApplyInfo(collected, "복지로 또는 주민센터", "https://www.bokjiro.go.kr/apply");
        collectApplyInfo(linkOnly, null, "https://www.kosaf.go.kr");
        collectApplyInfo(registered, "수집한 원문", "https://www.bokjiro.go.kr/apply");
        insertGuide(registered, true, true, "https://housing.seoul.go.kr/site/main/home");

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L))
                        .param("policyIds", collected + "," + linkOnly + "," + registered))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[7].item").value("APPLY_METHOD"))
                .andExpect(jsonPath("$.data.rows[7].values[0].text").value("복지로 또는 주민센터"))
                .andExpect(jsonPath("$.data.rows[7].values[0].structured.online").value(true))
                .andExpect(jsonPath("$.data.rows[7].values[0].structured.offline").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[7].values[0].structured.siteName").value("복지로"))
                .andExpect(jsonPath("$.data.rows[7].values[1].text").value("한국장학재단 온라인"))
                .andExpect(jsonPath("$.data.rows[7].values[2].text").value("서울주거포털 온라인·방문"));
    }

    @Test
    void 받고_있는_정책과_중복_제한이_있으면_그_정책_이름으로_확인_필요를_준다() throws Exception {
        long received = insertPolicy("받고 있는 지원");
        long rent = insertPolicy("청년 월세 지원");
        long other = insertPolicy("다른 지원");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(rent, other));
        given(memberPolicyListReader.trackedPolicies(1L))
                .willReturn(List.of(new TrackedPolicy(received, PolicyOrigin.RECEIVING)));
        insertRelation(received, rent, "NOT_ALLOWED", "ACTIVE");

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", rent + "," + other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[6].values[0].text").value("받고 있는 지원과 중복 불가"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.rows[6].values[0].highlight").value(true))
                .andExpect(jsonPath("$.data.rows[6].values[1].text").value("등록된 제한 정보 없음"))
                .andExpect(jsonPath("$.data.rows[6].values[1].result").value(nullValue()));
    }

    @Test
    void 중복_칸은_비교하지_않는_정책과의_제한도_이름으로_쓰고_내_목록_밖_정책과_함께_받을_수_있음은_뺀다() throws Exception {
        long kPass = insertPolicy("K-패스");
        long rent = insertPolicy("청년 월세 지원");
        long localTransit = insertPolicy("지자체 교통비 지원");
        long scholarship = insertPolicy("국가장학금");
        long stranger = insertPolicy("다른 지역 지원");
        long pending = insertPolicy("검수 중인 지원");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(kPass, rent, scholarship));
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(kPass, PolicyOrigin.FAVORITE),
                new TrackedPolicy(rent, PolicyOrigin.FAVORITE), new TrackedPolicy(scholarship, PolicyOrigin.FAVORITE)));
        insertRelation(kPass, localTransit, "NEEDS_CHECK", "ACTIVE");
        insertRelation(kPass, rent, "ALLOWED", "ACTIVE");
        insertRelation(rent, stranger, "ALLOWED", "ACTIVE");
        insertRelation(rent, scholarship, "ALLOWED", "ACTIVE");
        insertRelation(rent, pending, "NOT_ALLOWED", "PENDING_REVIEW");

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", kPass + "," + rent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[6].values[0].text")
                        .value("청년 월세 지원과 함께 받을 수 있음 / 지자체 교통비 지원과 중복 확인 필요"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.rows[6].values[0].highlight").value(false))
                .andExpect(jsonPath("$.data.rows[6].values[1].text")
                        .value("K-패스와 함께 받을 수 있음 / 국가장학금과 함께 받을 수 있음"))
                .andExpect(jsonPath("$.data.rows[6].values[1].result").value(nullValue()));
    }

    @Test
    void 등록된_관계가_없으면_공고에_적힌_중복_제한을_확인_필요로_보여준다() throws Exception {
        long voucher = insertPolicy("평생교육이용권");
        long plain = insertPolicy("제한이 안 적힌 지원");
        long related = insertPolicy("관계를 등록한 지원");
        setSelectionCriteria(voucher, "○ 만 19세 이상\n○ 타 이용권 중복수혜 불가");
        setSelectionCriteria(related, "○ 타 장학금 중복수혜 불가");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(voucher, plain, related));
        insertRelation(plain, related, "ALLOWED", "ACTIVE");

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", voucher + "," + related))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[6].item").value("DUPLICATE"))
                .andExpect(jsonPath("$.data.rows[6].values[0].text").value("공고에 적힌 중복 제한: 타 이용권 중복수혜 불가"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.rows[6].values[0].highlight").value(false));
        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", plain + "," + related))
                .andExpect(jsonPath("$.data.rows[6].values[1].text").value("제한이 안 적힌 지원과 함께 받을 수 있음"))
                .andExpect(jsonPath("$.data.rows[6].values[1].result").value(nullValue()));
    }

    /** 열 머리의 상태는 신청한 정책의 공고 문장으로도 정해진다. 중복 칸이 '제한 정보 없음'이면 한 열에서 말이 다르다. */
    @Test
    void 신청한_정책의_공고가_제한하면_중복_칸에도_그_문장을_보여준다() throws Exception {
        long applied = insertPolicy("푸른장학금");
        long scholarship = insertPolicy("희망장학금");
        long rent = insertPolicy("청년 월세 지원");
        setSelectionCriteria(applied, "○ 타 기관 장학금 수혜자 제외");
        insertApprovedRule(scholarship, "나이", "age", "GTE", "19", "만 19세 이상");
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "2004-03"))));
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(scholarship, rent));
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(applied, PolicyOrigin.APPLYING)));

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", scholarship + "," + rent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policies[0].status").value("DUPLICATE_CHECK"))
                .andExpect(jsonPath("$.data.rows[6].values[0].text")
                        .value("받고 있거나 신청한 푸른장학금 공고에 적힌 중복 제한: 타 기관 장학금 수혜자 제외"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.rows[6].values[0].highlight").value(false))
                .andExpect(jsonPath("$.data.rows[6].values[1].text").value("등록된 제한 정보 없음"));
    }

    /** 같은 정책이 두 번 올라와 묶였으면(duplicate_of) 신청한 정책이 자기 자신과 중복이라고 하지 않는다. */
    @Test
    void 신청한_정책과_같은_정책으로_묶인_정책은_중복으로_보지_않는다() throws Exception {
        long shown = insertPolicy("희망장학금");
        long applied = insertPolicy("희망장학금 지원사업");
        long sameAsShown = insertPolicy("희망장학금 지원");
        long other = insertPolicy("푸른장학금");
        for (long policyId : List.of(shown, applied, sameAsShown)) {
            setSelectionCriteria(policyId, "○ 타 장학금 수혜자 제외");
            insertApprovedRule(policyId, "나이", "age", "GTE", "19", "만 19세 이상");
        }
        insertApprovedRule(other, "나이", "age", "GTE", "19", "만 19세 이상");
        jdbcClient.sql("UPDATE policies SET duplicate_of = :shown WHERE id IN (:duplicates)")
                .param("shown", shown).param("duplicates", List.of(applied, sameAsShown)).update();
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "2004-03"))));
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(shown, sameAsShown, other));
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(applied, PolicyOrigin.APPLYING)));

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", shown + "," + sameAsShown + "," + other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policies[0].status").value("NOTICE_CHECK"))
                .andExpect(jsonPath("$.data.policies[1].status").value("NOTICE_CHECK"))
                .andExpect(jsonPath("$.data.policies[2].status").value("DUPLICATE_CHECK"));
    }

    @Test
    void 중복_칸에는_신청한_정책을_가리키는_문장을_빠뜨리지_않는다() throws Exception {
        long applied = insertPolicy("국가장학금");
        long living = insertPolicy("대학생 생활비 지원");
        long related = insertPolicy("대학생 식권 지원");
        String limits = "○ 타 지자체 지원사업과 중복 불가\n○ 유사사업 참여자는 중복지원 불가\n○ 국가장학금 수혜자는 지원 제외";
        setSelectionCriteria(living, limits);
        setSelectionCriteria(related, limits);
        insertRelation(applied, related, "NOT_ALLOWED", "ACTIVE");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(living, related));
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(applied, PolicyOrigin.RECEIVING)));

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", living + "," + related))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[6].values[0].text").value("공고에 적힌 중복 제한: "
                        + "국가장학금 수혜자는 지원 제외 / 타 지자체 지원사업과 중복 불가 / 유사사업 참여자는 중복지원 불가"))
                // 등록된 관계로 이미 말한 정책은 문장을 더하지 않는다
                .andExpect(jsonPath("$.data.rows[6].values[1].text").value("국가장학금과 중복 불가 / 공고에 적힌 중복 제한: "
                        + "타 지자체 지원사업과 중복 불가 / 유사사업 참여자는 중복지원 불가"));
    }

    @Test
    void 비교하지_않는_정책과_함께_받을_수_있어도_비교하는_정책과_관계가_없으면_공고의_제한을_붙인다() throws Exception {
        long scholarship = insertPolicy("지역 장학금");
        long compared = insertPolicy("국가장학금");
        long allowed = insertPolicy("청년 월세 지원");
        setSelectionCriteria(scholarship, "○ 타 장학금 중복수혜 불가");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(scholarship, compared, allowed));
        given(memberPolicyListReader.trackedPolicies(1L)).willReturn(List.of(new TrackedPolicy(allowed, PolicyOrigin.FAVORITE)));
        insertRelation(scholarship, allowed, "ALLOWED", "ACTIVE");

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", scholarship + "," + compared))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[6].values[0].text")
                        .value("청년 월세 지원과 함께 받을 수 있음 / 공고에 적힌 중복 제한: 타 장학금 중복수혜 불가"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value("UNKNOWN"));
        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", scholarship + "," + allowed))
                .andExpect(jsonPath("$.data.rows[6].values[0].text").value("청년 월세 지원과 함께 받을 수 있음"))
                .andExpect(jsonPath("$.data.rows[6].values[0].result").value(nullValue()));
    }

    @Test
    void 중복_분석은_등록된_관계가_없으면_공고에_적힌_중복_제한을_근거로_준다() throws Exception {
        long voucher = insertPolicy("평생교육이용권");
        long scholarship = insertPolicy("지역 장학금");
        long plain = insertPolicy("제한이 안 적힌 지원");
        setSelectionCriteria(voucher, "○ 타 이용권 중복수혜 불가");
        setSelectionCriteria(scholarship, "○ 타 장학금 중복수혜 불가");
        jdbcClient.sql("UPDATE policies SET source_url = 'https://www.gov.kr/voucher' WHERE id = :id").param("id", voucher).update();
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(voucher, scholarship, plain));

        mockMvc.perform(get("/api/v1/me/duplicate-analysis").with(member(1L))
                        .param("policyIds", voucher + "," + scholarship + "," + plain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pairs", hasSize(3)))
                .andExpect(jsonPath("$.data.pairs[0].message")
                        .value("두 정책의 공고에 중복 제한 내용이 있어요. 함께 받을 수 있는지 확인해 주세요."))
                .andExpect(jsonPath("$.data.pairs[0].evidenceExcerpt")
                        .value("평생교육이용권: 타 이용권 중복수혜 불가 / 지역 장학금: 타 장학금 중복수혜 불가"))
                .andExpect(jsonPath("$.data.pairs[0].evidenceUrl").value(nullValue()))
                .andExpect(jsonPath("$.data.pairs[0].relationType").value(nullValue()))
                .andExpect(jsonPath("$.data.pairs[1].message")
                        .value("평생교육이용권 공고에 중복 제한 내용이 있어요. 함께 받을 수 있는지 확인해 주세요."))
                .andExpect(jsonPath("$.data.pairs[1].evidenceExcerpt").value("타 이용권 중복수혜 불가"))
                .andExpect(jsonPath("$.data.pairs[1].evidenceUrl").value("https://www.gov.kr/voucher"))
                .andExpect(jsonPath("$.data.pairs[1].evidenceDate").value(nullValue()))
                .andExpect(jsonPath("$.data.pairs[2].evidenceExcerpt").value("타 장학금 중복수혜 불가"))
                .andExpect(jsonPath("$.data.warnings", empty()));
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

    /** 소득 조건이 '또는'으로 묶였으면 다른 조건으로도 통과하고, 비교할 수 없는 소득 조건도 '소득 기준 없음'은 아니다. */
    @Test
    void 소득_칸은_또는으로_묶인_조건과_비교할_수_없는_소득_조건을_반영한다() throws Exception {
        long either = insertPolicy("소득 또는 1인 가구 정책 (예시)");
        long unstructured = insertPolicy("소득 기준이 글로만 있는 정책 (예시)");
        given(memberPolicyListReader.favoritePolicyIds(1L)).willReturn(List.of(either, unstructured));
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "2004-03",
                "householdSize", 1), 1, AmountAnswer.exact(9_000_000))));
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type,
                            profile_field, rule_operator, rule_value, unit, criterion_text, rule_status)
                        VALUES (:either, 1, 'AND', '나이', 'CORE', 'age', 'GTE', '60', NULL, '만 60세 이상', 'APPROVED'),
                               (:either, 2, 'OR', '소득', 'CORE', 'householdMonthlyIncome', 'LTE', '100', 'MEDIAN_PERCENT',
                                '기준중위소득 100% 이하', 'APPROVED'),
                               (:either, 2, 'OR', '가구원 수', 'CORE', 'householdSize', 'EQ', '1', NULL, '1인 가구', 'APPROVED'),
                               (:unstructured, 1, 'AND', '소득', 'EXTRA', 'householdMonthlyIncome', 'UNSTRUCTURED', NULL, NULL,
                                '소득이 적은 순으로 선정', 'APPROVED')
                        """)
                .param("either", either).param("unstructured", unstructured).update();

        mockMvc.perform(get("/api/v1/me/comparisons").with(member(1L)).param("policyIds", either + "," + unstructured))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[3].values[0].text").value("기준중위소득 100% 이하"))
                .andExpect(jsonPath("$.data.rows[3].values[0].result").value("PASS"))
                .andExpect(jsonPath("$.data.rows[3].values[1].text").value("소득이 적은 순으로 선정"))
                .andExpect(jsonPath("$.data.rows[3].values[1].result").value("UNKNOWN"));
    }

    private void insertApprovedRule(long policyId, String name, String field, String operator, String value, String criterion) {
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type,
                            profile_field, rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url,
                            rule_status, rule_version, recheck_required)
                        VALUES (:policyId, 1, 'AND', :name, 'CORE', :field, :operator, :value, NULL, :criterion,
                            :criterion, 'https://www.gov.kr', 'APPROVED', 1, FALSE)
                        """)
                .param("policyId", policyId)
                .param("name", name)
                .param("field", field)
                .param("operator", operator)
                .param("value", value)
                .param("criterion", criterion)
                .update();
    }

    private void collectApplyInfo(long policyId, String method, String applyUrl) {
        jdbcClient.sql("UPDATE policies SET apply_method_text = :method, apply_url = :applyUrl WHERE id = :id")
                .param("method", method)
                .param("applyUrl", applyUrl)
                .param("id", policyId)
                .update();
    }

    private void insertGuide(long policyId, boolean online, boolean offline, String applyUrl) {
        jdbcClient.sql("""
                        INSERT INTO policy_application_guides (policy_id, online_available, offline_available, apply_url)
                        VALUES (:policyId, :online, :offline, :applyUrl)
                        """)
                .param("policyId", policyId)
                .param("online", online)
                .param("offline", offline)
                .param("applyUrl", applyUrl)
                .update();
    }

    private void insertIncomeRule(long policyId, String basisType, String criterion, BigDecimal ratio, String kosaf) {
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

    private void insertPolicyDocument(long policyId, long documentId, String requirement, int order) {
        jdbcClient.sql("""
                        INSERT INTO policy_documents (policy_id, document_id, requirement, gov_check, validity_text, source_text, sort_order)
                        VALUES (:policyId, :documentId, :requirement, FALSE, NULL, '원문', :order)
                        """)
                .param("policyId", policyId)
                .param("documentId", documentId)
                .param("requirement", requirement)
                .param("order", order)
                .update();
    }

    private void setSelectionCriteria(long policyId, String text) {
        jdbcClient.sql("UPDATE policies SET selection_criteria = :text WHERE id = :id")
                .param("text", text).param("id", policyId).update();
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
