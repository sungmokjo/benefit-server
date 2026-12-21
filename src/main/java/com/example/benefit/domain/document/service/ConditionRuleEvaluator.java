package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.entity.ConditionOperator;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 조건 규칙을 프로필 값과 비교한다. 값이 없거나 모름·응답 안 함이면, 또는 비교할 수 없는 타입이면 UNKNOWN.
 */
public final class ConditionRuleEvaluator {

    private static final Set<String> UNANSWERED = Set.of("UNKNOWN", "DECLINED");

    private ConditionRuleEvaluator() {
    }

    public static RuleOutcome evaluate(ConditionRule rule, Map<String, Object> attributes) {
        Object actual = attributes.get(rule.field());
        if (actual == null || (actual instanceof String text && UNANSWERED.contains(text))) {
            return RuleOutcome.UNKNOWN;
        }
        return switch (rule.operator()) {
            case EQ -> anyEqual(List.of(rule.value()), actual);
            case NE -> anyEqual(List.of(rule.value()), actual).negate();
            case IN -> rule.value() instanceof Collection<?> candidates ? anyEqual(candidates, actual) : RuleOutcome.UNKNOWN;
            case NOT_IN -> rule.value() instanceof Collection<?> candidates
                    ? anyEqual(candidates, actual).negate() : RuleOutcome.UNKNOWN;
            case GT, GTE, LT, LTE -> compare(rule.operator(), rule.value(), actual);
        };
    }

    private static RuleOutcome anyEqual(Collection<?> candidates, Object actual) {
        Collection<?> actualValues = actual instanceof Collection<?> values ? values : List.of(actual);
        boolean undecidable = false;
        for (Object candidate : candidates) {
            for (Object value : actualValues) {
                Boolean matched = matchesEqual(candidate, value);
                if (Boolean.TRUE.equals(matched)) {
                    return RuleOutcome.MATCH;
                }
                undecidable |= matched == null;
            }
        }
        return undecidable ? RuleOutcome.UNKNOWN : RuleOutcome.NO_MATCH;
    }

    private static Boolean matchesEqual(Object expected, Object actual) {
        if (expected == null || actual == null) {
            return null;
        }
        if (expected instanceof Number) {
            BigDecimal actualNumber = toNumber(actual);
            return actualNumber == null ? null : toNumber(expected).compareTo(actualNumber) == 0;
        }
        if (expected instanceof Boolean expectedBoolean) {
            Boolean actualBoolean = toBoolean(actual);
            return actualBoolean == null ? null : expectedBoolean.equals(actualBoolean);
        }
        return expected.toString().equals(actual.toString());
    }

    private static RuleOutcome compare(ConditionOperator operator, Object expected, Object actual) {
        BigDecimal expectedNumber = toNumber(expected);
        BigDecimal actualNumber = toNumber(actual);
        if (expectedNumber == null || actualNumber == null) {
            return RuleOutcome.UNKNOWN;
        }
        int comparison = actualNumber.compareTo(expectedNumber);
        return RuleOutcome.of(switch (operator) {
            case GT -> comparison > 0;
            case GTE -> comparison >= 0;
            case LT -> comparison < 0;
            case LTE -> comparison <= 0;
            default -> throw new IllegalArgumentException("Not a numeric operator: " + operator);
        });
    }

    private static BigDecimal toNumber(Object value) {
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (value instanceof String text) {
            try {
                return new BigDecimal(text.strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static Boolean toBoolean(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            if (text.equalsIgnoreCase("true")) {
                return true;
            }
            if (text.equalsIgnoreCase("false")) {
                return false;
            }
        }
        return null;
    }
}
