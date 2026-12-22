package com.example.benefit.domain.income.dto;

/** 소득 기준 대조 결과. 자격 판정이 아니라 소득 조건 하나만 본 결과다. */
public enum IncomeCheckResult {
    PASS,
    FAIL,
    UNKNOWN
}
