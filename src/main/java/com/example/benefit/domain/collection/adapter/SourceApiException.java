package com.example.benefit.domain.collection.adapter;

/**
 * 원천 API 호출·응답 오류. 메시지는 ApiKey.scrub을 거쳐 인증키가 없다.
 * 원인 예외는 키가 든 주소를 메시지에 담고 있을 수 있어 붙이지 않는다.
 */
public class SourceApiException extends RuntimeException {

    public SourceApiException(String message) {
        super(message);
    }
}
