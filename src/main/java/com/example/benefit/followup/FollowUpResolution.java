package com.example.benefit.followup;

/**
 * 보완 질문 응답의 처리 구분 (ONB-04).
 * 30일 재질문 억제는 ANSWERED·UNKNOWN·DECLINED 모두에 적용된다(한 번 답하면 당분간 다시 묻지 않음).
 */
public enum FollowUpResolution {
    /** 실제 값으로 답함 → 프로필에 반영. */
    ANSWERED,
    /** '모름'으로 답함 → 프로필엔 반영 안 하되 당분간 재질문 안 함. */
    UNKNOWN,
    /** '응답 안 함'으로 답함 → 프로필엔 반영 안 하되 당분간 재질문 안 함. */
    DECLINED
}
