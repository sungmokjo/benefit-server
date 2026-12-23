package com.example.benefit.domain.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.onboarding.OnboardingService;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.InputType;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Question;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.StepQuestions;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConditionFieldsTest {

    @Test
    void 상황_입력에_새로_생긴_질문도_조건_규칙에_쓸_수_있다() {
        OnboardingService onboardingService = mock(OnboardingService.class);
        given(onboardingService.getQuestions()).willReturn(new OnboardingQuestionsResponse(List.of(
                new StepQuestions(OnboardingStep.EDUCATION, "학력", 3, List.of(
                        new Question("Q_NEW", "newQuestion", "새 질문", InputType.SINGLE_SELECT, false, null, null))))));

        assertThat(new ConditionFields(onboardingService).names())
                .contains("newQuestion", "separateHousehold", "disability")
                .doesNotContain("disabilty");
    }
}
