package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.segment.service.SegmentService;
import com.example.benefit.onboarding.OnboardingStore.Header;
import com.example.benefit.onboarding.dto.OnboardingCompleteResponse;
import com.example.benefit.onboarding.dto.OnboardingProgressResponse;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.StepQuestions;
import com.example.benefit.onboarding.dto.StepAnswersRequest;
import com.example.benefit.onboarding.dto.StepSaveResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 상황 입력(온보딩) 서비스 (ONB-03). 응답은 {@link OnboardingStore}에 암호화 저장한다.
 * 판정 job id는 자리표시자다.
 */
@Service
public class OnboardingServiceImpl implements OnboardingService {

    private final OnboardingStore store;
    private final OnboardingQuestions questions;
    private final AnswerChecker answerChecker;
    private final SensitiveAnswerGuard sensitiveAnswerGuard;
    private final SegmentService segmentService;

    public OnboardingServiceImpl(OnboardingStore store, OnboardingQuestions questions, AnswerChecker answerChecker,
                                 SensitiveAnswerGuard sensitiveAnswerGuard, SegmentService segmentService) {
        this.segmentService = segmentService;
        this.store = store;
        this.questions = questions;
        this.answerChecker = answerChecker;
        this.sensitiveAnswerGuard = sensitiveAnswerGuard;
    }

    @Override
    public OnboardingQuestionsResponse getQuestions() {
        List<StepQuestions> steps = Arrays.stream(OnboardingStep.values())
                .map(step -> new StepQuestions(step, step.label(), step.ordinal() + 1, questions.of(step)))
                .toList();
        return new OnboardingQuestionsResponse(steps);
    }

    @Override
    public OnboardingProgressResponse getProgress(Long memberId) {
        Header header = store.header(memberId);
        Set<OnboardingStep> answered = store.answeredSteps(memberId);

        List<OnboardingProgressResponse.StepProgress> steps = Arrays.stream(OnboardingStep.values())
                .map(step -> new OnboardingProgressResponse.StepProgress(
                        step, step.label(), step.ordinal() + 1, answered.contains(step)))
                .toList();

        return new OnboardingProgressResponse(
                header.status(), firstUnansweredStep(answered), steps, header.updatedAt());
    }

    /** enum 순서상 첫 미응답 단계. 모두 응답됐으면 마지막 단계. */
    private OnboardingStep firstUnansweredStep(Set<OnboardingStep> answered) {
        OnboardingStep[] all = OnboardingStep.values();
        for (OnboardingStep step : all) {
            if (!answered.contains(step)) {
                return step;
            }
        }
        return all[all.length - 1];
    }

    @Override
    @Transactional
    public StepSaveResponse saveStep(Long memberId, OnboardingStep step, StepAnswersRequest request) {
        answerChecker.checkStep(step, request.answers());
        sensitiveAnswerGuard.check(memberId, request.answers());
        store.saveStep(memberId, step, request.answers());
        return new StepSaveResponse(step, true, OffsetDateTime.now());
    }

    @Override
    public OnboardingCompleteResponse complete(Long memberId, String idempotencyKey) {
        store.complete(memberId);
        // TODO(ELG-01): 실제 비동기 판정 job 생성. 현재는 자리표시자.
        String jobId = "elg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Segment segment = segmentService.primary(memberId);
        return new OnboardingCompleteResponse(jobId, segment, segment.label());
    }
}
