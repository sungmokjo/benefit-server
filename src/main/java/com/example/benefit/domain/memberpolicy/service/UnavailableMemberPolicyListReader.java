package com.example.benefit.domain.memberpolicy.service;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 관심 정책·신청 이력 저장소가 생기기 전까지 쓰는 기본 구현. 항상 빈 목록이라
 * 비교(API-057)는 409 NOT_IN_FAVORITES, 중복 분석(API-058)은 policyIds를 직접 넣어야 쓸 수 있다.
 */
@Component
class UnavailableMemberPolicyListReader implements MemberPolicyListReader {

    @Override
    public List<Long> favoritePolicyIds(Long memberId) {
        return List.of();
    }

    @Override
    public List<TrackedPolicy> trackedPolicies(Long memberId) {
        return List.of();
    }
}
