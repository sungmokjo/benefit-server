package com.example.benefit.common.enums;

/**
 * 생활 상황 세그먼트 (명세 5장 SEG-01).
 */
public enum Segment {
    UNIVERSITY_STUDENT("대학생"),
    JOB_SEEKER("취업준비생"),
    EARLY_CAREER("사회초년생"),
    WORKER("직장인"),
    NEWLYWED("신혼부부"),
    MIDDLE_AGED("중장년"),
    YOUTH("청년"),
    DEFAULT("기본");

    private final String label;

    Segment(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
