package com.example.benefit.domain.document.entity;

public enum DocumentRequirement {
    /** 필수 */
    REQUIRED,
    /** 선택 */
    OPTIONAL,
    /** 조건부('해당자에 한함') — 조건을 프로필과 비교해 '내게 필요'를 정한다 */
    CONDITIONAL
}
