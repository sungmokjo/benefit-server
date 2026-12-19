package com.example.benefit.domain.eligibility.entity;

/**
 * 규칙 비교 연산자. 값(rule_value)은 쉼표로 구분한다(IN·NOT_IN은 후보 목록, BETWEEN은 '하한,상한', 양 끝 포함).
 * UNSTRUCTURED는 원문만 있고 구조화하지 못한 규칙이라 항상 판단 불가(U3).
 */
public enum RuleOperator {
    EQ, NE, IN, NOT_IN, GTE, LTE, BETWEEN, UNSTRUCTURED
}
