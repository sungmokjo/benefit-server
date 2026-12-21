package com.example.benefit.onboarding.dto;

import com.example.benefit.common.enums.OnboardingStep;

import java.util.List;

/**
 * API-013 상황 입력 질문 목록 응답.
 */
public record OnboardingQuestionsResponse(List<StepQuestions> steps) {

    public record StepQuestions(
            OnboardingStep step,
            String label,
            int order,
            List<Question> questions
    ) {
    }

    public record Question(
            String questionId,
            String key,
            String label,
            InputType inputType,
            boolean required,
            String helpText,
            List<Option> options
    ) {
    }

    public record Option(String value, String label) {
    }

    public enum InputType {
        SINGLE_SELECT, MULTI_SELECT, NUMBER, AMOUNT, DATE, YEAR_MONTH, TEXT
    }
}
