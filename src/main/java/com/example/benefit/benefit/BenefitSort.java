package com.example.benefit.benefit;

/**
 * 내 맞춤 혜택 목록 정렬 (API-034).
 */
public enum BenefitSort {
    /** 추천순(기본): 판정 상태 노출 순서 → 마감 임박순. */
    RECOMMENDED,
    /** 마감 임박순: 신청 열린 정책을 마감 빠른 순으로, 상시·마감 지난 정책은 뒤로. */
    DEADLINE,
    /** 최신 등록순: 적재 시각(createdAt) 늦은 순. */
    LATEST
}
