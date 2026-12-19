package com.example.benefit.domain.income.dto;

/** 판단 불가 사유(ELG-02 공통 코드). */
public enum UnknownReason {
    /** 사용자 값 없음 */
    U1_NO_USER_VALUE,
    /** 구간 입력이 기준선에 걸침 */
    U2_RANGE_BOUNDARY,
    /** 원문 기준이 구조화되지 않음 */
    U3_UNSTRUCTURED_RULE,
    /** 기준 종류가 다름(예: 소득인정액 기준인데 월소득만 있음) */
    U4_BASIS_MISMATCH,
    /** 기준값 없음 */
    U5_REFERENCE_MISSING
}
