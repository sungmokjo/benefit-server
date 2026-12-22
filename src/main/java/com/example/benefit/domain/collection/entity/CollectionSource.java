package com.example.benefit.domain.collection.entity;

/** 정책 데이터 원천(DAT-01). MANUAL은 운영자 직접 입력이라 수집 대상이 아니다. */
public enum CollectionSource {
    GOV24,
    BOKJIRO_CENTRAL,
    BOKJIRO_LOCAL,
    YOUTH_CENTER,
    KOSAF,
    MANUAL
}
