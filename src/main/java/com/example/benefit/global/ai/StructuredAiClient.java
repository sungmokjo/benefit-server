package com.example.benefit.global.ai;

/**
 * JSON 구조가 정해진 출력을 받는 AI 포트. 출력 값은 반드시 {@link AiOutputGuard}로 검증한 뒤 쓴다.
 */
public interface StructuredAiClient {

    /** 설정상 호출할 수 있는지. false면 generate는 항상 {@link AiUnavailableException}. */
    boolean available();

    /** outputType의 필드 구조대로 생성한다. 실패하면 {@link AiUnavailableException}. */
    <T> T generate(AiPrompt prompt, Class<T> outputType);
}
