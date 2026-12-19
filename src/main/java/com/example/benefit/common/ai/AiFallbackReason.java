package com.example.benefit.common.ai;

/** AI 블록을 보여주지 못하는 이유(available=false). 화면은 원문으로 대체한다. */
public enum AiFallbackReason {
    /** 원문이 너무 짧아 풀어 쓸 것이 없음 */
    SOURCE_TOO_SHORT,
    /** 생성 중 */
    GENERATING,
    /** AI-04 검증을 두 번 통과하지 못함 */
    VALIDATION_FAILED,
    /** AI를 쓸 수 없음(설정 꺼짐·API 오류) */
    LLM_UNAVAILABLE,
    /** 내 정보가 거의 없어 예시를 만들 수 없음 */
    TOO_MANY_UNKNOWN
}
