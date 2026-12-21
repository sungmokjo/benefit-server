package com.example.benefit.common.enums;

/**
 * 신청 진행 상태 (명세 5장 MY-01).
 */
public enum ApplicationStatus {
    PREPARING("준비 중"),
    APPLIED("신청 완료"),
    UNDER_REVIEW("심사 중"),
    SELECTED("선정"),
    NOT_SELECTED("미선정"),
    PAID("지급 완료");

    private final String label;

    ApplicationStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
