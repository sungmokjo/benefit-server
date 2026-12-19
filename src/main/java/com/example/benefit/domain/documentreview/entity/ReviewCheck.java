package com.example.benefit.domain.documentreview.entity;

public enum ReviewCheck {
    /** 발급일과 원문 유효기간 */
    ISSUE_DATE,
    /** 등본 세대원 수와 프로필 가구원 수 */
    HOUSEHOLD_SIZE,
    /** 같은 정책으로 올린 서류 간 성명 일치 */
    NAME_MATCH,
    /** 정책 체크리스트 대비 누락 */
    MISSING_FROM_CHECKLIST
}
