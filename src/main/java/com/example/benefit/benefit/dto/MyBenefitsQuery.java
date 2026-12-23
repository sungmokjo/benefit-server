package com.example.benefit.benefit.dto;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.PolicyType;

/**
 * API-034 내 맞춤 혜택 목록 필터. 모든 값은 선택(null이면 미적용).
 * status가 null이면 조건이 없어 판정하지 못한 정책(NOT_JUDGED)은 빠진다.
 */
public record MyBenefitsQuery(
        MatchStatus status,
        PolicyType policyType,
        Category category
) {

    private static final MyBenefitsQuery ALL = new MyBenefitsQuery(null, null, null);

    /** 필터 없음. */
    public static MyBenefitsQuery all() {
        return ALL;
    }
}
