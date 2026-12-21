package com.example.benefit.benefit.dto;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.enums.Segment;

/**
 * API-036 전체 정책 검색 조건 (BEN-03). 모든 값은 선택(null이면 미적용).
 * 지역·필터 코드는 API-014/API-117 참조.
 */
public record PolicySearchQuery(
        String keyword,
        Category category,
        PolicyType policyType,
        String regionCode,
        Segment segment
) {
}
