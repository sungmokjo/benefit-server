package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.segment.service.SegmentService;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import com.example.benefit.followup.FollowUpQuestionCatalog.OnboardingField;
import com.example.benefit.onboarding.OnboardingStore.Header;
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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * 상황 입력(온보딩) 서비스 (ONB-03). 응답은 {@link OnboardingStore}에 암호화 저장한다.
 * 판정 job id는 자리표시자다.
 */
@Service
public class OnboardingServiceImpl implements OnboardingService {

    static final String SENSITIVE_HELP =
            "민감정보 처리에 동의한 경우에만 답할 수 있어요. 동의하지 않으려면 '응답 안 함'을 골라 주세요";
    private static final Option DECLINED = new Option("DECLINED", "응답 안 함");

    private final OnboardingStore store;
    private final FollowUpQuestionCatalog catalog;
    private final SensitiveAnswerGuard sensitiveAnswerGuard;
    private final SegmentService segmentService;

    public OnboardingServiceImpl(OnboardingStore store, FollowUpQuestionCatalog catalog,
                                 SensitiveAnswerGuard sensitiveAnswerGuard, SegmentService segmentService) {
        this.segmentService = segmentService;
        this.store = store;
        this.catalog = catalog;
        this.sensitiveAnswerGuard = sensitiveAnswerGuard;
    }

    @Override
    public OnboardingQuestionsResponse getQuestions() {
        List<StepQuestions> steps = Arrays.stream(OnboardingStep.values())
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
                                    DECLINED))
            );
        }
        // 그 외 단계는 판정이 읽는 필드 카탈로그(FollowUpQuestionCatalog)에서 만든다 — 키·선택지 값이 판정·보완 질문과 같다.
        return catalog.onboardingFields(step).stream()
                .map(field -> new Question(
                        "Q_" + field.key(),
                        field.key(),
                        field.label(),
                        InputType.valueOf(field.answerType().name()),
                        false,
                        field.sensitive() ? SENSITIVE_HELP : null,
                        optionsOf(field),
                        field.sensitive(),
                        field.showIf()))
                .toList();
    }

    /** 민감 질문에는 '응답 안 함'을 더한다. 동의하지 않은 회원도 답을 고친 뒤 다음 단계로 갈 수 있어야 한다. */
    private static List<Option> optionsOf(OnboardingField field) {
        if (field.options() == null) {
            return null;
        }
        Stream<Option> options = field.options().stream().map(o -> new Option(o.value(), o.label()));
        return (field.sensitive() ? Stream.concat(options, Stream.of(DECLINED)) : options).toList();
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
    public StepSaveResponse saveStep(Long memberId, OnboardingStep step, StepAnswersRequest request) {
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
