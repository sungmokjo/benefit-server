package com.example.benefit.domain.comparison.repository;

/** 정책 간 중복 수혜 관계(DUP-02). */
public enum RelationType {
    ALLOWED,
    NOT_ALLOWED,
    AMOUNT_REDUCED,
    CONDITIONAL,
    NEEDS_CHECK
}
