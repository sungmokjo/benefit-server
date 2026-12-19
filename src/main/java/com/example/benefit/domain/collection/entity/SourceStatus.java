package com.example.benefit.domain.collection.entity;

/** OK: 정상, STALE: 최근 수집 실패로 데이터가 오래됐을 수 있음, STOPPED: 운영자가 중지. */
public enum SourceStatus {
    OK,
    STALE,
    STOPPED
}
