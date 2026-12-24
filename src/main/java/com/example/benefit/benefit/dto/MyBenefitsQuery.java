package com.example.benefit.benefit.dto;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.PolicyType;

/**
 * API-034 내 맞춤 혜택 목록 필터. 모든 값은 선택(null이면 미적용).
 * status가 null이면 일부 조건이 맞지 않거나(PARTIAL) 신청이 끝났거나(CLOSED) 판정하지 못한(NOT_JUDGED) 정책은 빠진다.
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
