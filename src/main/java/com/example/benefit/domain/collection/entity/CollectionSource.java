package com.example.benefit.domain.collection.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 정책 데이터 원천(DAT-01). MANUAL은 운영자 직접 입력이라 수집 대상이 아니다.
 * displayName은 정책 상세의 출처 표시('정부24 공공서비스(혜택) 정보 · 원천 수정 …')에 쓴다.
 */
@Getter
@RequiredArgsConstructor
public enum CollectionSource {
    GOV24("정부24 공공서비스(혜택) 정보"),
    BOKJIRO_CENTRAL("복지로 복지서비스 정보"),
    BOKJIRO_LOCAL("복지로 지자체 복지서비스 정보"),
    YOUTH_CENTER("온통청년 청년정책 정보"),
    KOSAF("한국장학재단 학자금지원정보"),
    MANUAL("운영자 등록");

    private final String displayName;
}
