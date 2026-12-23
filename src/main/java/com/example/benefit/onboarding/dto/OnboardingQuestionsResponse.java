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
            List<Option> options,
            boolean sensitive,
            ShowIf showIf
    ) {

        /** sensitive: 민감정보라 처리 동의(SENSITIVE)가 있어야 답할 수 있다. 동의 없이 저장하면 403. */
        public Question(String questionId, String key, String label, InputType inputType, boolean required,
                        String helpText, List<Option> options) {
            this(questionId, key, label, inputType, required, helpText, options, false, null);
        }
    }

    /**
     * 분기 조건. 같은 단계의 다른 질문에 이 답을 골랐을 때만 질문을 보여 준다. 항상 보여 주는 질문은 null이다.
     *
     * @param field 기준이 되는 질문의 key
     * @param in    기준 질문의 답이 이 중 하나면 보여 준다
     */
    public record ShowIf(String field, List<String> in) {
    }

    public record Option(String value, String label) {
    }

    public enum InputType {
        SINGLE_SELECT, MULTI_SELECT, NUMBER, AMOUNT, DATE, YEAR_MONTH, TEXT
    }
}
