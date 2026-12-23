package com.example.benefit.benefit.dto;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.PolicyType;

/**
 * API-034 내 맞춤 혜택 목록 필터. 모든 값은 선택(null이면 미적용).
 * category는 정책 분야 컬럼(DAT-02) 적재 전까지 매칭 대상이 없어, 값을 주면 빈 결과가 된다.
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
