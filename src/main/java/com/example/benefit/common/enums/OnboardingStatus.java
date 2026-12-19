package com.example.benefit.common.enums;

/**
 * 상황 입력(온보딩) 진행 상태.
 */
public enum OnboardingStatus {
    NOT_STARTED,   // 시작 전
    IN_PROGRESS,   // 진행 중(임시 저장됨)
    COMPLETED      // 완료(판정 요청됨)
}
