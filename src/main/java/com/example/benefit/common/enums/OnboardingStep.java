package com.example.benefit.common.enums;

/**
 * 상황 입력 단계 (명세 5장 ONB-03).
 */
public enum OnboardingStep {
    BASIC("기본"),
    HOUSEHOLD("가구"),
    EDUCATION("학력"),
    ECONOMY("경제"),
    EMPLOYMENT("취업"),
    HOUSING("주거"),
    OTHER("기타");

    private final String label;

    OnboardingStep(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
