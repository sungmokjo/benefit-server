package com.example.benefit.followup;

import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.followup.dto.FollowUpAnswerResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse;

/**
 * 판정 보완 질문 서비스 계약 (ONB-04). 구현체는 현재 스텁.
 */
public interface FollowUpService {

    /** API-020: 내 보완 질문 목록. */
    FollowUpQuestionsResponse list(Long memberId);

    /** API-028: 지금 답할 수 있는 보완 질문 수. {@link #list}에서 같은 질문(questionId)을 한 번만 센 수다. */
    int count(Long memberId);

    /** API-021: 보완 질문 응답 저장 → 재판정(비동기). */
    FollowUpAnswerResponse answer(Long memberId, String questionId, FollowUpAnswerRequest request);
}
