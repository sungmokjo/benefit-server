package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.onboarding.dto.OnboardingCompleteResponse;
import com.example.benefit.onboarding.dto.OnboardingProgressResponse;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.InputType;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Option;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Question;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.StepQuestions;
import com.example.benefit.onboarding.dto.StepAnswersRequest;
import com.example.benefit.onboarding.dto.StepSaveResponse;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * {@link OnboardingService} 스텁 구현. 명세 포맷에 맞춘 예시 데이터를 반환한다.
 * 영속화·판정 엔진 연동 전까지의 계약 확인용.
 */
@Service
public class OnboardingServiceStub implements OnboardingService {

    @Override
    public OnboardingQuestionsResponse getQuestions() {
        OnboardingStep[] all = OnboardingStep.values();
        List<StepQuestions> steps = Arrays.stream(all)
                .map(step -> new StepQuestions(step, step.label(), step.ordinal() + 1, questionsFor(step)))
                .toList();
        return new OnboardingQuestionsResponse(steps);
    }

    private List<Question> questionsFor(OnboardingStep step) {
        if (step == OnboardingStep.BASIC) {
            return List.of(
                    new Question("Q_BIRTH", "birthYearMonth", "태어난 연월", InputType.YEAR_MONTH, true, null, null),
                    new Question("Q_REGION", "regionCode", "거주 지역", InputType.SINGLE_SELECT, true,
                            "지역 코드는 /api/v1/codes/regions 에서 조회", null),
                    new Question("Q_GENDER", "gender", "성별", InputType.SINGLE_SELECT, false, null,
                            List.of(new Option("MALE", "남성"), new Option("FEMALE", "여성"),
                                    new Option("DECLINED", "응답 안 함")))
            );
        }
        // 그 외 단계는 질문 상세(Notion 링크) 확정 후 채운다.
        return List.of();
    }

    @Override
    public OnboardingProgressResponse getProgress(Long memberId) {
        List<OnboardingProgressResponse.StepProgress> steps = Arrays.stream(OnboardingStep.values())
                .map(step -> new OnboardingProgressResponse.StepProgress(
                        step, step.label(), step.ordinal() + 1, false))
                .toList();
        return new OnboardingProgressResponse(
                OnboardingStatus.NOT_STARTED, OnboardingStep.BASIC, steps, null);
    }

    @Override
    public StepSaveResponse saveStep(Long memberId, OnboardingStep step, StepAnswersRequest request) {
        // TODO: 회원별 단계 응답 영속화(멱등)
        return new StepSaveResponse(step, true, OffsetDateTime.now());
    }

    @Override
    public OnboardingCompleteResponse complete(Long memberId, String idempotencyKey) {
        // TODO: 세그먼트 분류(SEG-01) + 판정 엔진(ELG-01) 비동기 작업 생성
        String jobId = "elg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Segment segment = Segment.DEFAULT;
        return new OnboardingCompleteResponse(jobId, segment, segment.label());
    }
}
