package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.Evaluation;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.referencevalue.dto.MedianIncome;
import com.example.benefit.domain.referencevalue.service.MedianIncomeService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    private Judgment judge(List<EligibilityRule> rules, Map<String, Object> attributes) {
        Policy policy = mock(Policy.class);
        given(policy.isApplyAlwaysOpen()).willReturn(true);
        return engine.judge(policy, rules, new MemberProfile(null, attributes), false, LocalDateTime.of(2026, 12, 17, 10, 0));
    }

    private static List<String> results(Judgment judgment) {
        return judgment.reasons().stream()
                .filter(reason -> !reason.conditionName().equals(EligibilityEngine.PERIOD_CONDITION))
                .map((EligibilityReason reason) -> reason.conditionName() + " " + reason.result())
                .toList();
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
