package com.example.benefit.onboarding.dto;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-015 상황 입력 진행 상태 조회 응답.
 */
public record OnboardingProgressResponse(
        OnboardingStatus status,
        OnboardingStep currentStep,
        List<StepProgress> steps,
        OffsetDateTime updatedAt
) {

    public record StepProgress(
            OnboardingStep step,
            String label,
            int order,
            boolean answered
    ) {
    }
}
