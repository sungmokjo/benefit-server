package com.example.benefit.domain.memberpolicy.service;

import java.util.List;

/**
 * 회원의 관심 정책(관심·알림 기능)과 신청 이력(마이페이지 기능) 조회 포트.
 * 그 기능들이 저장소를 만들면 그쪽을 읽는 구현으로 바꾼다.
 */
public interface MemberPolicyListReader {

    /** 관심 정책 ID(등록 순). */
    List<Long> favoritePolicyIds(Long memberId);

    /** 신청 중(APPLYING)·수령 중(RECEIVING) 정책. */
    List<TrackedPolicy> trackedPolicies(Long memberId);

    /** 목록에 없어 이름만 적은 받은 지원의 이름(최근에 적은 순, 겹치지 않게). 너무 많으면 최근 것만 준다. */
    List<String> receivedNames(Long memberId);
}
