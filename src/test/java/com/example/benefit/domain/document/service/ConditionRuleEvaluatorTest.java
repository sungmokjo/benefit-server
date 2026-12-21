package com.example.benefit.domain.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.document.entity.ConditionOperator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ConditionRuleEvaluatorTest {

    @Test
    void EQ는_불리언_숫자_문자열을_비교한다() {
        assertThat(evaluate("separateHousehold", ConditionOperator.EQ, true, Map.of("separateHousehold", true)))
                .isEqualTo(RuleOutcome.MATCH);
        assertThat(evaluate("separateHousehold", ConditionOperator.EQ, true, Map.of("separateHousehold", "false")))
                .isEqualTo(RuleOutcome.NO_MATCH);
        assertThat(evaluate("householdSize", ConditionOperator.EQ, 3, Map.of("householdSize", 3L)))
                .isEqualTo(RuleOutcome.MATCH);
        assertThat(evaluate("housingType", ConditionOperator.NE, "OWNED", Map.of("housingType", "MONTHLY_RENT")))
                .isEqualTo(RuleOutcome.MATCH);
    }

    @Test
    void 값이_없거나_모름_응답_안_함이면_판단_불가() {
        assertThat(evaluate("separateHousehold", ConditionOperator.EQ, true, Map.of()))
                .isEqualTo(RuleOutcome.UNKNOWN);
        assertThat(evaluate("separateHousehold", ConditionOperator.EQ, true, Map.of("separateHousehold", "UNKNOWN")))
                .isEqualTo(RuleOutcome.UNKNOWN);
        assertThat(evaluate("separateHousehold", ConditionOperator.NE, true, Map.of("separateHousehold", "DECLINED")))
                .isEqualTo(RuleOutcome.UNKNOWN);
    }

    @Test
    void 타입이_맞지_않으면_판단_불가() {
        assertThat(evaluate("separateHousehold", ConditionOperator.EQ, true, Map.of("separateHousehold", "yes")))
                .isEqualTo(RuleOutcome.UNKNOWN);
        assertThat(evaluate("age", ConditionOperator.GTE, 19, Map.of("age", "스무 살")))
                .isEqualTo(RuleOutcome.UNKNOWN);
    }

    @Test
    void IN과_NOT_IN은_목록과_비교하고_프로필_값이_목록이면_하나라도_겹치면_해당() {
        assertThat(evaluate("housingType", ConditionOperator.IN, List.of("MONTHLY_RENT", "JEONSE"),
                Map.of("housingType", "JEONSE"))).isEqualTo(RuleOutcome.MATCH);
        assertThat(evaluate("housingType", ConditionOperator.NOT_IN, List.of("MONTHLY_RENT", "JEONSE"),
                Map.of("housingType", "JEONSE"))).isEqualTo(RuleOutcome.NO_MATCH);
        assertThat(evaluate("targetGroups", ConditionOperator.IN, List.of("DISABLED"),
                Map.of("targetGroups", List.of("VETERAN", "DISABLED")))).isEqualTo(RuleOutcome.MATCH);
        assertThat(evaluate("housingType", ConditionOperator.IN, "JEONSE",
                Map.of("housingType", "JEONSE"))).isEqualTo(RuleOutcome.UNKNOWN);
    }

    @Test
    void 숫자_비교() {
        Map<String, Object> profile = Map.of("age", 24);
        assertThat(evaluate("age", ConditionOperator.GT, 24, profile)).isEqualTo(RuleOutcome.NO_MATCH);
        assertThat(evaluate("age", ConditionOperator.GTE, 24, profile)).isEqualTo(RuleOutcome.MATCH);
        assertThat(evaluate("age", ConditionOperator.LT, 34.5, profile)).isEqualTo(RuleOutcome.MATCH);
        assertThat(evaluate("age", ConditionOperator.LTE, 23, profile)).isEqualTo(RuleOutcome.NO_MATCH);
    }

    private static RuleOutcome evaluate(String field, ConditionOperator operator, Object value,
                                        Map<String, Object> profile) {
        return ConditionRuleEvaluator.evaluate(new ConditionRule(field, operator, value), profile);
    }
}
