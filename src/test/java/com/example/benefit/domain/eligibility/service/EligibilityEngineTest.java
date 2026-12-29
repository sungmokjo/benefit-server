package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.Evaluation;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Evaluated;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.GroupOutcome;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.PeriodState;
import java.util.List;
import org.junit.jupiter.api.Test;

class EligibilityEngineTest {

    private static final GroupOutcome CORE_PASS = new GroupOutcome(ConditionType.CORE, RuleResult.PASS);
    private static final GroupOutcome CORE_UNKNOWN = new GroupOutcome(ConditionType.CORE, RuleResult.UNKNOWN);
    private static final GroupOutcome EXTRA_FAIL = new GroupOutcome(ConditionType.EXTRA, RuleResult.FAIL);
    private static final GroupOutcome EXTRA_UNKNOWN = new GroupOutcome(ConditionType.EXTRA, RuleResult.UNKNOWN);

    @Test
    void 상태는_ELG_02_순서대로_처음_해당하는_것이다() {
        assertThat(classify(List.of(new GroupOutcome(ConditionType.CORE, RuleResult.FAIL)), PeriodState.UPCOMING, true))
                .isEqualTo(MatchStatus.NOT_ELIGIBLE);
        assertThat(classify(List.of(CORE_PASS, EXTRA_FAIL), PeriodState.UPCOMING, false)).isEqualTo(MatchStatus.UPCOMING);
        assertThat(classify(List.of(CORE_PASS, EXTRA_UNKNOWN), PeriodState.CLOSED, false)).isEqualTo(MatchStatus.CLOSED);
        assertThat(classify(List.of(CORE_PASS, EXTRA_FAIL), PeriodState.CLOSED, false)).isEqualTo(MatchStatus.PARTIAL);
        assertThat(classify(List.of(CORE_UNKNOWN, EXTRA_FAIL), PeriodState.OPEN, false)).isEqualTo(MatchStatus.PARTIAL);
        assertThat(classify(List.of(CORE_PASS, EXTRA_UNKNOWN), PeriodState.OPEN, true)).isEqualTo(MatchStatus.NEEDS_INFO);
        assertThat(classify(List.of(CORE_PASS), PeriodState.ALWAYS, true)).isEqualTo(MatchStatus.DUPLICATE_CHECK);
        assertThat(classify(List.of(CORE_PASS), PeriodState.OPEN, false)).isEqualTo(MatchStatus.LIKELY);
    }

    @Test
    void 공고에서_확인할_것이_더_남아도_중복_수혜_제한이_있으면_그것부터_알린다() {
        assertThat(EligibilityEngine.classify(List.of(CORE_PASS, EXTRA_UNKNOWN), PeriodState.OPEN, true, false))
                .isEqualTo(MatchStatus.DUPLICATE_CHECK);
        assertThat(EligibilityEngine.classify(List.of(CORE_PASS), PeriodState.UNSTRUCTURED, true, false))
                .isEqualTo(MatchStatus.DUPLICATE_CHECK);
        // 회원이 답할 것이 있으면 먼저 묻고, 맞지 않는 조건이 있으면 그것이 먼저다
        assertThat(EligibilityEngine.classify(List.of(CORE_UNKNOWN), PeriodState.OPEN, true, true)).isEqualTo(MatchStatus.NEEDS_INFO);
        assertThat(EligibilityEngine.classify(List.of(CORE_PASS, EXTRA_FAIL, EXTRA_UNKNOWN), PeriodState.OPEN, true, false))
                .isEqualTo(MatchStatus.PARTIAL);
    }

    @Test
    void 회원이_더_답할_것이_없으면_추가_정보_대신_공고_확인이_필요하다() {
        // 조건이 공고에 글로만 있음
        assertThat(EligibilityEngine.classify(List.of(CORE_PASS, EXTRA_UNKNOWN), PeriodState.OPEN, false, false))
                .isEqualTo(MatchStatus.NOTICE_CHECK);
        // 신청 기간만 글로 있음
        assertThat(EligibilityEngine.classify(List.of(CORE_PASS), PeriodState.UNSTRUCTURED, false, false))
                .isEqualTo(MatchStatus.NOTICE_CHECK);
        // 답할 것이 하나라도 있으면 먼저 묻는다
        assertThat(EligibilityEngine.classify(List.of(CORE_UNKNOWN), PeriodState.UNSTRUCTURED, false, true))
                .isEqualTo(MatchStatus.NEEDS_INFO);
        // 맞지 않는 조건이 있으면 확인할 것이 남아도 일부 조건 미충족
        assertThat(EligibilityEngine.classify(List.of(CORE_PASS, EXTRA_FAIL, EXTRA_UNKNOWN), PeriodState.OPEN, false, false))
                .isEqualTo(MatchStatus.PARTIAL);
    }

    @Test
    void AND는_FAIL_우선_OR는_PASS_우선으로_합성한다() {
        assertThat(EligibilityEngine.compose(List.of(of(GroupLogic.AND, RuleResult.UNKNOWN), of(GroupLogic.AND, RuleResult.FAIL))).result())
                .isEqualTo(RuleResult.FAIL);
        assertThat(EligibilityEngine.compose(List.of(of(GroupLogic.AND, RuleResult.PASS), of(GroupLogic.AND, RuleResult.UNKNOWN))).result())
                .isEqualTo(RuleResult.UNKNOWN);
        assertThat(EligibilityEngine.compose(List.of(of(GroupLogic.OR, RuleResult.FAIL), of(GroupLogic.OR, RuleResult.PASS))).result())
                .isEqualTo(RuleResult.PASS);
        assertThat(EligibilityEngine.compose(List.of(of(GroupLogic.OR, RuleResult.FAIL), of(GroupLogic.OR, RuleResult.UNKNOWN))).result())
                .isEqualTo(RuleResult.UNKNOWN);
        assertThat(EligibilityEngine.compose(List.of(of(GroupLogic.OR, RuleResult.FAIL), of(GroupLogic.OR, RuleResult.FAIL))).result())
                .isEqualTo(RuleResult.FAIL);
    }

    @Test
    void 근거_문장에_확정_표현을_쓰지_않는다() {
        String pass = EligibilityEngine.sentence("나이", "만 19~34세", new Evaluation(RuleResult.PASS, null, "만 22세", null, null));
        String unknown = EligibilityEngine.sentence("소득", "기준중위소득 60% 이하",
                new Evaluation(RuleResult.UNKNOWN, UnknownReason.U5_REFERENCE_MISSING, null, null, null));

        assertThat(pass).isEqualTo("[충족] 나이: 만 22세 — 기준 '만 19~34세'");
        assertThat(unknown).startsWith("[확인 필요] 소득: ");
        assertThat(List.of(pass, unknown)).noneMatch(text -> text.contains("받을 수 있어요") || text.contains("대상입니다"));
    }

    /** 판단하지 못한 조건이 있으면 회원이 더 입력해서 풀 수 있는 경우. */
    private static MatchStatus classify(List<GroupOutcome> outcomes, PeriodState period, boolean duplicateRestricted) {
        return EligibilityEngine.classify(outcomes, period, duplicateRestricted, true);
    }

    private static Evaluated of(GroupLogic logic, RuleResult result) {
        EligibilityRule rule = new EligibilityRule(1L, 1L, 1, logic, 0, "조건", ConditionType.EXTRA, "field",
                RuleOperator.EQ, "A", null, "기준", null, null, 1, false);
        return new Evaluated(rule, new Evaluation(result, result == RuleResult.UNKNOWN ? UnknownReason.U1_NO_USER_VALUE : null,
                null, null, null));
    }
}
