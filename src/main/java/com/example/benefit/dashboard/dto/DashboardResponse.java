package com.example.benefit.dashboard.dto;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.Segment;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * API-059 마이페이지 요약 응답 (MY-01, 관심·서류·신청 집계).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DashboardResponse(
        Segment segment,
        String segmentLabel,
        OnboardingStatus onboardingStatus,
        int matchedBenefitCount,
        int favoriteCount,
        int documentTodoCount,
        ApplicationSummary applications
) {

    /** 신청 진행 집계 (ApplicationStatus 기반). */
    public record ApplicationSummary(
            int preparing,
            int applied,
            int underReview,
            int done
    ) {
    }
}
