package com.example.benefit.followup.dto;

import jakarta.validation.constraints.NotNull;

/**
 * API-021 보완 질문 응답 요청 (ONB-04).
 * {@code value}에는 선택지 값, 숫자, 또는 'UNKNOWN'(모름)·'DECLINED'(응답 안 함)이 들어갈 수 있다.
 * 금액 응답은 {@code value}에 AmountAnswer 형태의 객체로 보낸다(mode/amount/min/max).
 */
public record FollowUpAnswerRequest(
        @NotNull Object value
) {
}
