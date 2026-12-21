package com.example.benefit.profile.dto;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.Segment;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * API-018 내 정보 조회 응답 (PRF-01).
 * 단계별 응답은 {@code answers}(단계 → 질문 key → 값)로 묶어서 준다.
 * 값이 없으면 null로 내려준다(명세 1장).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProfileResponse(
        Long memberId,
        Segment segment,
        String segmentLabel,
        OnboardingStatus onboardingStatus,
        Map<String, Map<String, Object>> answers,
        OffsetDateTime updatedAt
) {
}
