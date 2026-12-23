package com.example.benefit.benefit;

/**
 * 정책 목록 정렬 (API-036, 혜택 탐색 화면).
 */
public enum PolicySort {
    /** 최신 등록순(기본): 적재 시각(createdAt) 늦은 순. */
    LATEST,
    /** 마감 임박순: 신청 열린 정책을 마감 빠른 순으로, 상시·마감 지난 정책은 뒤로. */
    DEADLINE
}
