package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import com.example.benefit.followup.FollowUpQuestionCatalog.OnboardingField;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.InputType;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Option;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Question;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Stream;

/**
 * 상황 입력의 단계별 질문 (API-013). 저장하기 전에 답을 확인하는 {@link AnswerChecker}도 이 목록을 기준으로 한다.
 */
@Component
public class OnboardingQuestions {

    static final String SENSITIVE_HELP =
            "민감정보 처리에 동의한 경우에만 답할 수 있어요. 동의하지 않으려면 '응답 안 함'을 골라 주세요";
    private static final Option DECLINED = new Option("DECLINED", "응답 안 함");

    private final FollowUpQuestionCatalog catalog;

    public OnboardingQuestions(FollowUpQuestionCatalog catalog) {
        this.catalog = catalog;
    }

    public List<Question> of(OnboardingStep step) {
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
}
