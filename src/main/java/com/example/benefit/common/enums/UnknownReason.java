package com.example.benefit.common.enums;

/**
 * 판단 불가 원인 (명세 5장 ELG-01).
 */
public enum UnknownReason {
    U1_NO_USER_VALUE("사용자 값 없음"),
    U2_RANGE_BOUNDARY("사용자 값이 구간이라 경계 판단 불가"),
    U3_UNSTRUCTURED_RULE("규칙이 비정형(원문만 있음)"),
    U4_BASIS_MISMATCH("기준 유형 불일치"),
    U5_REFERENCE_MISSING("기준값 미등록");

    private final String label;

    UnknownReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 회원이 내 정보를 더 입력하면 판단할 수 있는 원인인지. 아니면 공고를 봐야 안다. */
    public boolean answerable() {
        return this == U1_NO_USER_VALUE || this == U2_RANGE_BOUNDARY || this == U4_BASIS_MISMATCH;
    }
}
