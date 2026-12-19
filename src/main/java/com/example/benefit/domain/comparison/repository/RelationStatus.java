package com.example.benefit.domain.comparison.repository;

/** PENDING_REVIEW(검수 전)는 사용자에게 보이지 않는다. RECHECK_REQUIRED는 원문이 바뀌어 다시 확인 중. */
public enum RelationStatus {
    PENDING_REVIEW,
    ACTIVE,
    RECHECK_REQUIRED
}
