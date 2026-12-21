package com.example.benefit.domain.auth.service;

/**
 * 로그인 후 보낼 화면 (API-002·004·005·006의 onboardingStatus).
 */
public enum LoginOnboardingStatus {
    CONSENT_REQUIRED, // 필수 동의 전 → S02
    IN_PROGRESS,      // 상황 입력 중 → S03
    COMPLETED         // 완료 → S05
}
