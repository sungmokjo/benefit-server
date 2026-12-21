package com.example.benefit.common.enums;

/**
 * 정책 분야 (명세 5장 SEG-01 매핑 초기값).
 */
public enum Category {
    SCHOLARSHIP_EDU("장학금·학자금·교육비"),
    HOUSING("주거"),
    EMPLOYMENT("취업·구직"),
    ASSET("자산 형성·금융"),
    LIVING("생활 안정"),
    FAMILY("결혼·출산·육아"),
    HEALTH("건강·의료");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
