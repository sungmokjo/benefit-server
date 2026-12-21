package com.example.benefit.onboarding.dto;

import com.example.benefit.common.enums.OnboardingStep;

import java.time.OffsetDateTime;

/**
 * API-016 단계별 응답 저장 결과.
 */
public record StepSaveResponse(
        OnboardingStep step,
        boolean answered,
        OffsetDateTime savedAt
) {
}
