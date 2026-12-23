package com.example.benefit.domain.collection.adapter;

/** 원천이 응답 본문의 결과 코드로 알린 오류(데이터 없음 등). 인증·한도 같은 포털 공통 오류와 구분한다. */
public class SourceResultException extends SourceApiException {

    public SourceResultException(String message) {
        super(message);
    }
}
