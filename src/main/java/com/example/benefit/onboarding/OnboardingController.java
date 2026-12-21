package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.onboarding.dto.OnboardingCompleteResponse;
import com.example.benefit.onboarding.dto.OnboardingProgressResponse;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse;
import com.example.benefit.onboarding.dto.StepAnswersRequest;
import com.example.benefit.onboarding.dto.StepSaveResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 상황 입력(온보딩) API — ONB-03 / 담당: 박정혁.
 * API-013, API-015, API-016, API-017.
 */
@RestController
@RequestMapping("/api/v1")
public class OnboardingController {

    private final OnboardingService onboardingService;

    public OnboardingController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    /** API-013 공개: 상황 입력 질문 목록. */
    @GetMapping("/onboarding/questions")
    public ApiResponse<OnboardingQuestionsResponse> getQuestions() {
        return ApiResponse.of(onboardingService.getQuestions());
    }

    /** API-015 회원: 상황 입력 진행 상태 조회. */
    @GetMapping("/me/onboarding")
    public ApiResponse<OnboardingProgressResponse> getProgress() {
        return ApiResponse.of(onboardingService.getProgress(CurrentMember.id()));
    }

    /** API-016 회원: 단계별 응답 저장(임시 저장, 멱등). */
    @PutMapping("/me/onboarding/steps/{step}")
    public ApiResponse<StepSaveResponse> saveStep(
            @PathVariable OnboardingStep step,
            @Valid @RequestBody StepAnswersRequest request) {
        return ApiResponse.of(onboardingService.saveStep(CurrentMember.id(), step, request));
    }

    /** API-017 회원: 상황 입력 완료·판정 요청(비동기 202). */
    @PostMapping("/me/onboarding/complete")
    public ResponseEntity<ApiResponse<OnboardingCompleteResponse>> complete(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        OnboardingCompleteResponse body = onboardingService.complete(CurrentMember.id(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.of(body));
    }
}
