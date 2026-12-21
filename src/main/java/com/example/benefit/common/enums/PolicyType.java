package com.example.benefit.common.enums;

/**
 * 정책 유형 (명세 5장 BEN-01, DAT-01).
 */
public enum PolicyType {
    CASH("현금"),
    VOUCHER("바우처"),
    LOAN("대출"),
    REDUCTION("감면"),
    SERVICE("서비스"),
    SCHOLARSHIP("장학금");

    private final String label;

    PolicyType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
