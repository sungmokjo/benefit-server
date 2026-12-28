package com.example.benefit.domain.documentreview.entity;

public enum ReviewCheck {
    /** 발급일과 원문 유효기간 */
    ISSUE_DATE,
    /** 등본·가족관계증명서에 적힌 사람 수와 프로필 가구원 수 */
    HOUSEHOLD_SIZE,
    /** 같은 정책으로 올린 서류 간 성명 일치 */
    NAME_MATCH,
    /** 정책 서류 목록에 없거나, 목록의 서류 대신 낸 것이거나, 원문의 이름만 맞춰 봤거나, 종류를 알아보지 못한 서류(아직 올리지 않은 필수 서류는 검토 목록의 누락 행으로 따로 준다) */
    MISSING_FROM_CHECKLIST
}
