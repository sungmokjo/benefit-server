package com.example.benefit.domain.collection.service;

/**
 * 원천 응답 형식이 바뀌었다(DAT-01 예외 처리: 응답 스키마 변경 감지 → 그 원천의 수집 중단 + 운영 경보, 다른 원천은 계속).
 * 메시지에는 인증키가 없어야 한다(던지는 쪽에서 ApiKey.scrub).
 */
public class SourceFormatException extends RuntimeException {
    public SourceFormatException(String message) {
        super(message);
    }
}
