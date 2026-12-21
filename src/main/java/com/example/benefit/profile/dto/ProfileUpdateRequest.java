package com.example.benefit.profile.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.Map;

/**
 * API-019 내 정보 수정 요청 (PRF-01). 바꾼 단계만 부분 전송.
 * {@code answers}: 단계(OnboardingStep) → 질문 key → 값.
 */
public record ProfileUpdateRequest(
        @NotEmpty Map<String, Map<String, Object>> answers
) {
}
