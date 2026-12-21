package com.example.benefit.onboarding.dto;

import com.example.benefit.common.enums.Segment;

/**
 * API-017 상황 입력 완료·판정 요청 응답.
 * 판정은 비동기(202) — 작업 ID(jobId)로 결과를 조회한다(명세 1장 비동기 규칙).
 * 세그먼트 자동 분류 결과(SEG-01)는 바로 내려준다.
 */
public record OnboardingCompleteResponse(
        String jobId,
        Segment segment,
        String segmentLabel
) {
}
