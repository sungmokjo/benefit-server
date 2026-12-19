package com.example.benefit.global.ai;

/** AI를 쓸 수 없음(설정 꺼짐, API 오류, 거절, 출력 잘림). 호출한 쪽은 원문만 보여주는 대체 응답으로 바꾼다. */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
