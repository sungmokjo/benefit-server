package com.example.benefit.onboarding;

import com.example.benefit.onboarding.dto.OnboardingCompleteResponse;
import com.example.benefit.onboarding.dto.OnboardingProgressResponse;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse;
import com.example.benefit.onboarding.dto.StepAnswersRequest;
import com.example.benefit.onboarding.dto.StepSaveResponse;
import com.example.benefit.common.enums.OnboardingStep;

/**
 * 상황 입력(온보딩) 도메인 서비스 계약 (ONB-03).
 * 구현체는 현재 명세 기준 스텁이며, 영속화(회원 상황 저장)·판정 엔진(ELG-01) 연동은 추후 붙인다.
 */
public interface OnboardingService {

    /** API-013 공개: 단계별 질문 목록. */
    OnboardingQuestionsResponse getQuestions();

    /** API-015 회원: 내 진행 상태. */
    OnboardingProgressResponse getProgress(Long memberId);

    /** API-016 회원: 단계 응답 임시 저장(멱등). */
    StepSaveResponse saveStep(Long memberId, OnboardingStep step, StepAnswersRequest request);

    /** API-017 회원: 완료 → 세그먼트 분류 + 판정 비동기 요청. */
    OnboardingCompleteResponse complete(Long memberId, String idempotencyKey);
}
