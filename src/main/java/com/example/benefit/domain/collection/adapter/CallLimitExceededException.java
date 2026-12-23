package com.example.benefit.domain.collection.adapter;

/**
 * 하루 호출 한도에 닿았다(우리가 센 한도나 원천의 한도 초과 응답). 상세 조회 중이면 거기서 멈추고
 * 남은 건 다음 수집으로 넘긴다(DAT-01 예외 처리: 일일 한도 초과 시 다음 주기로 이월).
 */
public class CallLimitExceededException extends SourceApiException {

    public CallLimitExceededException(String message) {
        super(message);
    }
}
