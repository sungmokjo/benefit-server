package com.example.benefit.followup.dto;

/**
 * API-021 보완 질문 응답 결과.
 * 응답을 저장하면 해당 조건을 다시 평가(재판정, 비동기 202). 결과는 jobId로 조회.
 */
public record FollowUpAnswerResponse(
        String questionId,
        String jobId
) {
}
