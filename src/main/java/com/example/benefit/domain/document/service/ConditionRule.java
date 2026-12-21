package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.entity.ConditionOperator;

/**
 * 조건부 서류의 '내게 필요' 판단 규칙. 예: separateHousehold EQ true
 *
 * @param value JSON 값 그대로(Boolean, 숫자, 문자열, IN/NOT_IN이면 목록)
 */
public record ConditionRule(String field, ConditionOperator operator, Object value) {
}
