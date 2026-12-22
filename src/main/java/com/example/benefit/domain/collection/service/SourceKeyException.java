package com.example.benefit.domain.collection.service;

/**
 * 원천이 인증키를 받지 않았다(만료·미등록·권한 없음. DAT-01 예외 처리: 인증키 만료 → 운영 경보).
 * 메시지에는 인증키가 없어야 한다(던지는 쪽에서 ApiKey.scrub).
 */
public class SourceKeyException extends RuntimeException {
    public SourceKeyException(String message) {
        super(message);
    }
}
