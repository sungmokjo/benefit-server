package com.example.benefit.domain.collection.entity;

/**
 * 원천 수집 상태(명세: OK / STALE / STOPPED).
 * OK: 정상, STALE: 최근 수집 실패로 직전 데이터를 유지(오래됐을 수 있음),
 * STOPPED: 응답 형식이 바뀌는 등으로 수집을 멈춤. 매일 수집에서 빠지고, 운영자가 고친 뒤 수동 수집(API-083)이 성공하면 OK로 돌아온다.
 */
public enum SourceStatus {
    OK,
    STALE,
    STOPPED
}
