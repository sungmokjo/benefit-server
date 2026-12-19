package com.example.benefit.domain.referencevalue.entity;

/**
 * 판정 기준값 유형(INC-03).
 */
public enum ReferenceType {

    /** 보건복지부 기준 중위소득(월) — 가구원 수별 */
    MEDIAN_INCOME,
    /** 한국장학재단 학자금 지원구간 경곗값(월 소득인정액) — 구간·가구원 수별. 참고용으로만 보여준다(INC-02) */
    KOSAF_BRACKET_BOUNDARY
}
