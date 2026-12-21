package com.example.benefit.onboarding.dto;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

/**
 * API-016 단계별 응답 저장(임시 저장) 요청.
 * 질문 key → 응답 값. 값에는 'UNKNOWN'(모름)·'DECLINED'(응답 안 함)도 들어갈 수 있다(ONB-03).
 */
public record StepAnswersRequest(
        @NotNull Map<String, Object> answers
) {
}
