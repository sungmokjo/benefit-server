package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.comparison.service.DuplicateLimits;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.Evaluation;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge.MemberContext;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.referencevalue.dto.MedianIncome;
import com.example.benefit.domain.referencevalue.service.MedianIncomeService;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 규칙 파일에 쓸 수 있는 조건들이 뜻대로 비교되는지(ADM-01, ELG-01). */
class ConditionEvaluatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    private final MedianIncomeService medianIncomeService = mock(MedianIncomeService.class);
    private final ConditionEvaluator evaluator = new ConditionEvaluator(medianIncomeService);
    private final EligibilityEngine engine = new EligibilityEngine(evaluator);

    @ParameterizedTest
    @CsvSource({
            "11, 11440, PASS", "11440, 11440, PASS", "11440, 11, UNKNOWN", "11440, 11680, FAIL", "11440, 26, FAIL",
            "'11440,26', 26, PASS", "41110, 41111, PASS", "51, 42, PASS"})
    void 시도까지만_입력해_시군구_규칙을_가를_수_없으면_확인_필요다(String target, String mine, RuleResult expected) {
        Evaluation evaluation = evaluator.evaluate(rule(1, GroupLogic.AND, "sigunguCode", RuleOperator.IN, target, null),
                new MemberProfile(mine, Map.of()), TODAY);

        assertThat(evaluation.result()).isEqualTo(expected);
        if (expected == RuleResult.UNKNOWN) {
            assertThat(evaluation.unknownReason()).isEqualTo(UnknownReason.U1_NO_USER_VALUE);
            assertThat(evaluation.missingField()).isEqualTo("sigunguCode");
            assertThat(evaluation.explanation()).contains("시·군·구를 자세히 입력");
        }
    }

    /** 규칙으로 적은 거주지도 정책 대상 지역(ResidenceCondition)과 같은 말로 보여준다. 코드는 회원이 알아볼 수 없다. */
    @ParameterizedTest
    @CsvSource({"11440, 11440, 서울특별시 마포구", "11440, 26, 부산광역시", "11, 11440, 서울특별시 마포구", "11440, , 입력 안 함"})
    void 거주지는_코드가_아니라_지역_이름으로_보여준다(String target, String mine, String expected) {
        assertThat(evaluator.evaluate(rule(1, GroupLogic.AND, "sigunguCode", RuleOperator.IN, target, null),
                new MemberProfile(mine, Map.of()), TODAY).myValueSummary()).isEqualTo(expected);
    }

    /** 회원은 가구 형태를 하나만 고를 수 있어, 자녀가 둘인 한부모가 '다자녀'를 골랐을 수 있다. */
    @ParameterizedTest
    @CsvSource({"SINGLE_PARENT, SINGLE_PARENT, PASS", "SINGLE_PARENT, MULTI_CHILD, UNKNOWN", "SINGLE_PARENT, GRANDPARENT, UNKNOWN",
            "SINGLE_PARENT, ONE_PERSON, FAIL", "SINGLE_PARENT, GENERAL, FAIL", "ONE_PERSON, SINGLE_PARENT, FAIL",
            "SINGLE_PARENT, , UNKNOWN"})
    void 함께_해당할_수_있는_가구_형태로_답했으면_미충족으로_끊지_않는다(String target, String mine, RuleResult expected) {
        Evaluation evaluation = evaluator.evaluate(rule(1, GroupLogic.AND, "householdType", RuleOperator.EQ, target, null),
                new MemberProfile(null, mine == null ? Map.of() : Map.of("householdType", mine)), TODAY);

        assertThat(evaluation.result()).isEqualTo(expected);
        assertThat(evaluation.missingField()).isEqualTo(mine == null ? "householdType" : null);
    }

    @ParameterizedTest
    @CsvSource({"2, 2, PASS, 자녀 2명", "2, 1, FAIL, 자녀 1명", "1, 0, FAIL, 자녀 없음"})
    void 자녀_수를_비교한다(String atLeast, int children, RuleResult expected, String summary) {
        Evaluation evaluation = evaluator.evaluate(rule(1, GroupLogic.AND, "childCount", RuleOperator.GTE, atLeast, null),
                new MemberProfile(null, Map.of("childCount", children)), TODAY);

        assertThat(evaluation.result()).isEqualTo(expected);
        assertThat(evaluation.myValueSummary()).isEqualTo(summary);
    }

    /** 막내가 기준보다 어리면 위 자녀가 기준에 드는지는 알 수 없다. 자녀가 하나면 그 아이가 막내다. */
    @ParameterizedTest
    @CsvSource({
            "LTE, 12, 2, 2020-03, PASS, 막내 만 6세", "LTE, 12, 2, 2010-03, FAIL, 막내 만 16세",
            "LTE, 0, 1, 2026-12, PASS, 막내 만 0세",
            "BETWEEN, '13,18', 2, 2010-03, PASS, 막내 만 16세", "BETWEEN, '13,18', 2, 2000-03, FAIL, 막내 만 26세",
            "BETWEEN, '13,18', 1, 2020-03, FAIL, 막내 만 6세", "BETWEEN, '13,18', 2, 2020-03, UNKNOWN, 막내 만 6세",
            "BETWEEN, '13,18', , 2020-03, UNKNOWN, 막내 만 6세"})
    void 막내_자녀_나이를_비교한다(RuleOperator operator, String value, Integer children, String birth, RuleResult expected,
                       String summary) {
        Map<String, Object> answers = new HashMap<>(Map.of("youngestChildBirthYearMonth", birth));
        if (children != null) {
            answers.put("childCount", children);
        }
        Evaluation evaluation = youngest(operator, value, answers);

        assertThat(evaluation.result()).isEqualTo(expected);
        assertThat(evaluation.myValueSummary()).isEqualTo(summary);
        assertThat(evaluation.missingField()).isNull(); // 막내의 생일을 다시 물어도 풀리지 않는다
    }

    /** 자녀가 없다고 답한 회원에게 자녀의 생일을 묻지 않는다. */
    @Test
    void 자녀가_없으면_막내_나이_조건은_미충족이고_자녀_수부터_묻는다() {
        Evaluation none = youngest(RuleOperator.LTE, "12", Map.of("childCount", 0));
        assertThat(none.result()).isEqualTo(RuleResult.FAIL);
        assertThat(none.myValueSummary()).isEqualTo("자녀 없음");

        assertThat(youngest(RuleOperator.LTE, "12", Map.of()).missingField()).isEqualTo("childCount");
        assertThat(youngest(RuleOperator.LTE, "12", Map.of("childCount", 2)).missingField())
                .isEqualTo("youngestChildBirthYearMonth");
        assertThat(youngest(RuleOperator.LTE, "12", Map.of("childCount", 2, "youngestChildBirthYearMonth", "DECLINED")))
                .isEqualTo(new Evaluation(RuleResult.UNKNOWN, UnknownReason.U1_NO_USER_VALUE, "응답 안 함", null, null));
    }

    /** 조손가구가 자기 자녀의 나이를 답했으면, 키우는 손주가 기준에 드는지는 알 수 없다. 손주의 나이로 다시 답할 수 있게 묻는다. */
    @Test
    void 조손가구는_막내_자녀가_어른이어도_미충족으로_단정하지_않는다() {
        Map<String, Object> grandparent = Map.of("householdType", "GRANDPARENT", "childCount", 1,
                "youngestChildBirthYearMonth", "1988-03");
        Evaluation evaluation = youngest(RuleOperator.LTE, "12", grandparent);
        assertThat(evaluation.result()).isEqualTo(RuleResult.UNKNOWN);
        assertThat(evaluation.missingField()).isEqualTo("youngestChildBirthYearMonth");
        assertThat(youngest(RuleOperator.BETWEEN, "13,18", grandparent).result()).isEqualTo(RuleResult.UNKNOWN);

        // 손주의 나이로 답했으면 그대로 비교한다
        Map<String, Object> teenager = Map.of("householdType", "GRANDPARENT", "childCount", 1,
                "youngestChildBirthYearMonth", "2010-03");
        assertThat(youngest(RuleOperator.LTE, "12", teenager).result()).isEqualTo(RuleResult.FAIL);
        assertThat(youngest(RuleOperator.LTE, "18", teenager).result()).isEqualTo(RuleResult.PASS);
    }

    @ParameterizedTest
    @CsvSource({"'LIVELIHOOD_OR_MEDICAL,HOUSING_OR_EDUCATION', HOUSING_OR_EDUCATION, PASS, 주거·교육급여 수급자",
            "'LIVELIHOOD_OR_MEDICAL,HOUSING_OR_EDUCATION', NEAR_POOR, FAIL, 차상위계층", "NEAR_POOR, NONE, FAIL, 해당 없음",
            "NEAR_POOR, , UNKNOWN, 입력 안 함"})
    void 수급_여부를_비교한다(String target, String mine, RuleResult expected, String summary) {
        Evaluation evaluation = welfare(target,
                new MemberProfile(null, mine == null ? Map.of() : Map.of("welfareStatus", mine)));

        assertThat(evaluation.result()).isEqualTo(expected);
        assertThat(evaluation.myValueSummary()).isEqualTo(summary);
        assertThat(evaluation.missingField()).isEqualTo(mine == null ? "welfareStatus" : null);
    }

    @ParameterizedTest
    @CsvSource({"FARMING, FARMING, , PASS, 농업·어업·임업", "FARMING, NONE, , FAIL, 해당 없음", "FARMING, NONE, SELF_EMPLOYED, FAIL, 해당 없음",
            // 자영업이라고 답했으면 사업을 하는지 다시 묻지 않는다
            "BUSINESS, , SELF_EMPLOYED, PASS, 자영업", "BUSINESS, NONE, SELF_EMPLOYED, PASS, 자영업", "'ART,BUSINESS', ART, , PASS, 예술 활동"})
    void 하는_일을_비교한다(String target, String mine, String employment, RuleResult expected, String summary) {
        Evaluation evaluation = workField(target, mine, employment);

        assertThat(evaluation.result()).isEqualTo(expected);
        assertThat(evaluation.myValueSummary()).isEqualTo(summary);
        assertThat(evaluation.missingField()).isNull();
    }

    /** 하나만 고르는 질문이라, 다른 일을 골랐으면 이 일도 같이 하는지는 알 수 없다. */
    @Test
    void 다른_일을_골랐으면_미충족으로_단정하지_않는다() {
        Evaluation evaluation = workField("FARMING", "BUSINESS", null);

        assertThat(evaluation.result()).isEqualTo(RuleResult.UNKNOWN);
        assertThat(evaluation.unknownReason()).isEqualTo(UnknownReason.U3_UNSTRUCTURED_RULE);
        assertThat(evaluation.missingField()).isNull();
        assertThat(workField("FARMING", null, "SELF_EMPLOYED").missingField()).isEqualTo("workField");
        assertThat(workField("BUSINESS", null, "EMPLOYED").missingField()).isEqualTo("workField");
    }

    @ParameterizedTest
    @CsvSource({
            "PREGNANT, PREGNANT, PASS, 임신 중",
            "'PREGNANT,AFTER_BIRTH', AFTER_BIRTH, PASS, 출산한 지 1년 이내",
            "'PREGNANT,AFTER_LOSS', AFTER_LOSS, PASS, 유산·사산한 지 1년 이내",
            "PREPARING, PREPARING, PASS, 임신 준비 중",
            "PREGNANT, NONE, FAIL, 해당 없음",
            "PREPARING, NONE, FAIL, 해당 없음",
            "'PREGNANT,AFTER_BIRTH', PREPARING, FAIL, 임신 준비 중"})
    void 임신과_출산_상황을_비교한다(String target, String mine, RuleResult expected, String summary) {
        Evaluation evaluation = pregnancy(target, mine);

        assertThat(evaluation.result()).isEqualTo(expected);
        assertThat(evaluation.myValueSummary()).isEqualTo(summary);
        assertThat(evaluation.missingField()).isNull();
    }

    /** 임신부도 곧 출산하고, 임신했을 때 쓴 돈을 출산한 뒤에 청구하는 정책도 있어 시기가 다르다고 떨어뜨리지 않는다. */
    @ParameterizedTest
    @CsvSource({"AFTER_BIRTH, PREGNANT", "PREGNANT, AFTER_BIRTH", "PREPARING, PREGNANT", "PREPARING, AFTER_BIRTH",
            // 유산·사산한 회원에게 유축기 대여처럼 아기를 낳은 사람의 정책을 맞다고 하지 않는다. 함께 지원하는 정책도 있어 빼지도 않는다
            "AFTER_BIRTH, AFTER_LOSS", "PREGNANT, AFTER_LOSS"})
    void 임신했거나_출산한_회원은_시기가_달라도_미충족으로_단정하지_않는다(String target, String mine) {
        Evaluation evaluation = pregnancy(target, mine);

        assertThat(evaluation.result()).isEqualTo(RuleResult.UNKNOWN);
        assertThat(evaluation.unknownReason()).isEqualTo(UnknownReason.U3_UNSTRUCTURED_RULE);
        assertThat(evaluation.missingField()).isNull();
    }

    @Test
    void 임신과_출산_상황을_답하지_않았으면_묻는다() {
        assertThat(pregnancy("PREGNANT", null).missingField()).isEqualTo("pregnancyStatus");
    }

    /** 수급자와 차상위계층은 소득인정액이 기준중위소득 50% 이하다. 이미 적은 소득인정액으로 알 수 있으면 다시 묻지 않는다. */
    @Test
    void 소득인정액이_중위소득_절반을_넘으면_수급_여부를_묻지_않고_미충족으로_본다() {
        given(medianIncomeService.findCurrent(1)).willReturn(Optional.of(median(2026, 2_000_000)));

        Evaluation over = welfare("NEAR_POOR", recognized(Map.of(), 1_000_001));
        assertThat(over.result()).isEqualTo(RuleResult.FAIL);
        assertThat(over.myValueSummary()).isEqualTo("소득인정액 기준중위소득 약 50%");

        assertThat(welfare("NEAR_POOR", recognized(Map.of(), 1_000_000)).missingField()).isEqualTo("welfareStatus");
        // 소득인정액보다 수급 여부를 직접 고른 답이 정확하다
        assertThat(welfare("NEAR_POOR", recognized(Map.of("welfareStatus", "NEAR_POOR"), 9_000_000)).result())
                .isEqualTo(RuleResult.PASS);
    }

    /** 의료급여는 의사상자, 이재민, 입양 아동처럼 소득을 보지 않고도 받는다. 소득이 많다고 빼지 않고 묻는다. */
    @Test
    void 의료급여를_받는지는_소득으로_정하지_않고_묻는다() {
        given(medianIncomeService.findCurrent(1)).willReturn(Optional.of(median(2026, 2_000_000)));

        assertThat(welfare("LIVELIHOOD_OR_MEDICAL,HOUSING_OR_EDUCATION", recognized(Map.of(), 9_000_000)).missingField())
                .isEqualTo("welfareStatus");
        assertThat(welfare("HOUSING_OR_EDUCATION,NEAR_POOR", recognized(Map.of(), 9_000_000)).result())
                .isEqualTo(RuleResult.FAIL);
    }

    /** 소득인정액은 대부분 모른다. 수급자나 차상위계층이라고 답했으면 50% 이하인 것은 알 수 있다. */
    @Test
    void 수급자나_차상위계층이면_소득인정액을_몰라도_중위소득_절반_이하로_본다() {
        MemberProfile poor = new MemberProfile(null, Map.of("welfareStatus", "NEAR_POOR", "recognizedIncome", "UNKNOWN"));
        Evaluation half = evaluator.evaluate(
                rule(1, GroupLogic.AND, "recognizedIncome", RuleOperator.LTE, "50", "MEDIAN_PERCENT"), poor, TODAY);
        assertThat(half.result()).isEqualTo(RuleResult.PASS);
        assertThat(half.myValueSummary()).isEqualTo("차상위계층");

        // 50%보다 낮은 기준에 드는지, 수급자가 아닌 회원이 50% 이하인지는 알 수 없다
        assertThat(evaluator.evaluate(rule(1, GroupLogic.AND, "recognizedIncome", RuleOperator.LTE, "32", "MEDIAN_PERCENT"),
                poor, TODAY).missingField()).isEqualTo("recognizedIncome");
        assertThat(evaluator.evaluate(rule(1, GroupLogic.AND, "recognizedIncome", RuleOperator.LTE, "50", "MEDIAN_PERCENT"),
                new MemberProfile(null, Map.of("welfareStatus", "NONE")), TODAY).missingField()).isEqualTo("recognizedIncome");
    }

    /** 소득을 보지 않고 의료급여를 받는 회원. 수급자를 뽑으려고 적은 소득 기준(50%)을 넘어도 수급자가 아니라고 할 수 없다. */
    @Test
    void 의료급여를_받는다고_답했으면_소득이_절반을_넘어도_미충족으로_단정하지_않는다() {
        given(medianIncomeService.findCurrent(1)).willReturn(Optional.of(median(2026, 2_000_000)));

        Evaluation medicalAid = recognizedLimit("50", recognized(Map.of("welfareStatus", "LIVELIHOOD_OR_MEDICAL"), 1_600_000));
        assertThat(medicalAid.result()).isEqualTo(RuleResult.UNKNOWN);
        assertThat(medicalAid.missingField()).as("더 답할 것은 없다").isNull();

        // 주거·교육급여와 차상위계층은 소득으로 정한다. 50%보다 높은 기준은 수급자를 가리키는 말이 아니라 소득 기준이다
        assertThat(recognizedLimit("50", recognized(Map.of("welfareStatus", "HOUSING_OR_EDUCATION"), 1_600_000)).result())
                .isEqualTo(RuleResult.FAIL);
        assertThat(recognizedLimit("65", recognized(Map.of("welfareStatus", "LIVELIHOOD_OR_MEDICAL"), 1_600_000)).result())
                .isEqualTo(RuleResult.FAIL);
    }

    private Evaluation recognizedLimit(String percent, MemberProfile profile) {
        return evaluator.evaluate(rule(1, GroupLogic.AND, "recognizedIncome", RuleOperator.LTE, percent, "MEDIAN_PERCENT"),
                profile, TODAY);
    }

    @Test
    void 연도를_적은_소득_기준은_그_해_기준중위소득으로_본다() {
        given(medianIncomeService.findCurrent(1)).willReturn(Optional.of(median(2026, 2_000_000)));
        given(medianIncomeService.findForYear(2027, 1)).willReturn(Optional.of(median(2027, 2_500_000)));
        given(medianIncomeService.findForYear(2028, 1)).willReturn(Optional.empty());
        MemberProfile profile = new MemberProfile(null, Map.of(), 1, AmountAnswer.exact(2_300_000));

        assertThat(income("MEDIAN_PERCENT", profile).result()).isEqualTo(RuleResult.FAIL);
        assertThat(income("MEDIAN_PERCENT_2027", profile).result()).isEqualTo(RuleResult.PASS);
        assertThat(income("MEDIAN_PERCENT_2028", profile).unknownReason()).isEqualTo(UnknownReason.U5_REFERENCE_MISSING);
        assertThat(income("MEDIAN_PERCENT_27", profile).unknownReason()).isEqualTo(UnknownReason.U3_UNSTRUCTURED_RULE);
    }

    @Test
    void 비교할_수_없는_조건은_보완_입력을_묻지_않는다() {
        Evaluation evaluation = evaluator.evaluate(
                rule(1, GroupLogic.AND, EligibilityRule.NO_FIELD, RuleOperator.UNSTRUCTURED, null, null),
                new MemberProfile(null, Map.of()), TODAY);

        assertThat(evaluation).isEqualTo(new Evaluation(RuleResult.UNKNOWN, UnknownReason.U3_UNSTRUCTURED_RULE, null, null, null));
    }

    /** 하나만 맞으면 되는 묶음에서 안 맞는 조건이 '미충족'으로 보이면 신청할 수 없는 것처럼 읽힌다. */
    @Test
    void 또는_묶음을_다른_조건으로_통과할_수_있으면_미충족은_근거에서_뺀다() {
        List<EligibilityRule> rules = List.of(
                rule(1, GroupLogic.OR, "employmentStatus", RuleOperator.EQ, "SEEKING", null),
                rule(1, GroupLogic.OR, "enrollmentStatus", RuleOperator.EQ, "ENROLLED", null));

        Judgment passed = judge(rules, Map.of("employmentStatus", "EMPLOYED", "enrollmentStatus", "ENROLLED"));
        assertThat(passed.status()).isEqualTo(MatchStatus.LIKELY);
        assertThat(results(passed)).containsExactly("enrollmentStatus PASS");

        Judgment undecided = judge(rules, Map.of("employmentStatus", "EMPLOYED"));
        assertThat(undecided.status()).isEqualTo(MatchStatus.NEEDS_INFO);
        assertThat(results(undecided)).containsExactly("enrollmentStatus UNKNOWN");
        assertThat(undecided.missingFields()).containsExactly("enrollmentStatus");

        Judgment failed = judge(rules, Map.of("employmentStatus", "EMPLOYED", "enrollmentStatus", "GRADUATED"));
        assertThat(failed.status()).isEqualTo(MatchStatus.NOT_ELIGIBLE);
        assertThat(results(failed)).containsExactly("employmentStatus FAIL", "enrollmentStatus FAIL");
    }

    /** 카드 문장도 이 값으로 고른다. 답해도 판정이 달라지지 않는 조건에 붙으면 상태와 문장이 어긋난다. */
    @Test
    void 물을_항목은_답하면_판정이_달라질_조건에만_붙인다() {
        EligibilityRule student = rule(1, GroupLogic.OR, "enrollmentStatus", RuleOperator.EQ, "ENROLLED", null);
        EligibilityRule jobSeeker = rule(1, GroupLogic.OR, "employmentStatus", RuleOperator.EQ, "SEEKING", null);
        EligibilityRule single = rule(2, GroupLogic.AND, "maritalStatus", RuleOperator.EQ, "SINGLE", null);

        // 재학생이라 첫 묶음은 이미 충족했다. 구직 여부는 비어 있어도 '확인 필요'로 보여주지도 묻지도 않는다
        Judgment undecided = judge(List.of(student, jobSeeker, single), Map.of("enrollmentStatus", "ENROLLED"));
        assertThat(undecided.status()).isEqualTo(MatchStatus.NEEDS_INFO);
        assertThat(results(undecided)).containsExactly("enrollmentStatus PASS", "maritalStatus UNKNOWN");
        assertThat(missingFields(undecided)).containsExactly(null, "maritalStatus");
        assertThat(undecided.missingFields()).containsExactly("maritalStatus");

        // 묶음이 이미 미충족이면 남은 조건에 답해도 달라지지 않는다
        EligibilityRule renter = rule(2, GroupLogic.AND, "housingType", RuleOperator.EQ, "MONTHLY_RENT", null);
        Judgment failed = judge(List.of(single, renter), Map.of("maritalStatus", "MARRIED"));
        assertThat(results(failed)).containsExactly("maritalStatus FAIL", "housingType UNKNOWN");
        assertThat(failed.missingFields()).isEmpty();
    }

    @Test
    void 지금_물을_수_없는_항목만_남으면_추가_정보를_청하지_않는다() {
        Policy policy = mock(Policy.class);
        given(policy.isApplyAlwaysOpen()).willReturn(true);
        given(policy.getTargetRegions()).willReturn("11440");
        List<EligibilityRule> rules = List.of(rule(1, GroupLogic.AND, "maritalStatus", RuleOperator.EQ, "SINGLE", null));

        Judgment asked = judge(policy, rules, Map.of(), Set.of("sigunguCode", "maritalStatus"));
        assertThat(asked.status()).isEqualTo(MatchStatus.NEEDS_INFO);
        assertThat(asked.missingFields()).containsExactly("sigunguCode", "maritalStatus");

        Judgment partly = judge(policy, rules, Map.of(), Set.of("maritalStatus"));
        assertThat(partly.status()).isEqualTo(MatchStatus.NEEDS_INFO);
        assertThat(partly.missingFields()).containsExactly("maritalStatus");

        Judgment none = judge(policy, rules, Map.of(), Set.of());
        assertThat(none.status()).isEqualTo(MatchStatus.NOTICE_CHECK);
        assertThat(none.missingFields()).isEmpty();
        assertThat(results(none)).containsExactly("거주 지역 UNKNOWN", "maritalStatus UNKNOWN");
    }

    private Judgment judge(List<EligibilityRule> rules, Map<String, Object> attributes) {
        Policy policy = mock(Policy.class);
        given(policy.isApplyAlwaysOpen()).willReturn(true);
        return judge(policy, rules, attributes, new FollowUpQuestionCatalog().fields());
    }

    private Judgment judge(Policy policy, List<EligibilityRule> rules, Map<String, Object> attributes, Set<String> askableFields) {
        return engine.judge(policy, rules, new MemberContext(1L, new MemberProfile(null, attributes), DuplicateLimits.NONE, askableFields),
                LocalDateTime.of(2026, 12, 17, 10, 0));
    }

    /** 신청 기간을 뺀 근거마다 회원에게 물을 항목. */
    private static List<String> missingFields(Judgment judgment) {
        return judgment.reasons().stream()
                .filter(reason -> !reason.conditionName().equals(EligibilityEngine.PERIOD_CONDITION))
                .map(EligibilityReason::missingField)
                .toList();
    }

    private static List<String> results(Judgment judgment) {
        return judgment.reasons().stream()
                .filter(reason -> !reason.conditionName().equals(EligibilityEngine.PERIOD_CONDITION))
                .map((EligibilityReason reason) -> reason.conditionName() + " " + reason.result())
                .toList();
    }

    private Evaluation youngest(RuleOperator operator, String value, Map<String, Object> answers) {
        return evaluator.evaluate(rule(1, GroupLogic.AND, "youngestChildAge", operator, value, null),
                new MemberProfile(null, answers), TODAY);
    }

    private Evaluation welfare(String target, MemberProfile profile) {
        return evaluator.evaluate(rule(1, GroupLogic.AND, "welfareStatus", RuleOperator.IN, target, null), profile, TODAY);
    }

    private Evaluation workField(String target, String mine, String employment) {
        Map<String, Object> answers = new HashMap<>();
        answers.put("workField", mine);
        answers.put("employmentStatus", employment);
        answers.values().removeIf(Objects::isNull);
        return evaluator.evaluate(rule(1, GroupLogic.AND, "workField", RuleOperator.IN, target, null),
                new MemberProfile(null, answers), TODAY);
    }

    private Evaluation pregnancy(String target, String mine) {
        return evaluator.evaluate(rule(1, GroupLogic.AND, "pregnancyStatus", RuleOperator.IN, target, null),
                new MemberProfile(null, mine == null ? Map.of() : Map.of("pregnancyStatus", mine)), TODAY);
    }

    private static MemberProfile recognized(Map<String, Object> answers, long won) {
        return new MemberProfile(null, answers, 1, null, AmountAnswer.exact(won), null);
    }

    private Evaluation income(String unit, MemberProfile profile) {
        return evaluator.evaluate(rule(1, GroupLogic.AND, "householdMonthlyIncome", RuleOperator.LTE, "100", unit), profile, TODAY);
    }

    private static EligibilityRule rule(int groupNo, GroupLogic logic, String field, RuleOperator operator, String value, String unit) {
        return new EligibilityRule(1L, 1L, groupNo, logic, 0, field, ConditionType.CORE, field, operator, value, unit,
                "기준", null, null, 1, false);
    }

    private static MedianIncome median(int year, long amount) {
        return new MedianIncome(year, LocalDate.of(year, 1, 1), 1, amount, year == 2026, null);
    }
}
