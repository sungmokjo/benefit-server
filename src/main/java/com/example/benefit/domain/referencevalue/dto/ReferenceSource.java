package com.example.benefit.domain.referencevalue.dto;

/**
 * 기준값 출처.
 */
public record ReferenceSource(String name, String url) {

    public static final String MEDIAN_INCOME_NAME = "보건복지부 기준 중위소득 고시";

    public static ReferenceSource medianIncome(String url) {
        return new ReferenceSource(MEDIAN_INCOME_NAME, url);
    }
}
