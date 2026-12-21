package com.example.benefit.domain.referencevalue.entity;

public enum ReferenceStatus {

    /** 등록됨 — 다른 운영자의 승인 전이라 판정에 쓰지 않는다 */
    DRAFT,
    /** 승인됨 — 적용 기간 안이면 판정에 쓴다 */
    ACTIVE,
    /** 더 이상 쓰지 않음 */
    RETIRED
}
