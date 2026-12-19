package com.example.benefit.domain.income.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 정책 소득 기준의 종류(INC-02). 원문이 어떤 소득인지 밝히지 않으면 UNSPECIFIED. */
@Getter
@RequiredArgsConstructor
public enum IncomeBasisType {
    HOUSEHOLD_MONTHLY("가구 월소득(기준중위소득 대비)"),
    RECOGNIZED_INCOME("소득인정액"),
    KOSAF_BRACKET("학자금 지원구간"),
    HEALTH_INSURANCE("건강보험료"),
    PERSONAL_ANNUAL("개인 연소득"),
    ASSET("재산"),
    UNSPECIFIED("기준 미기재");

    private final String label;
}
