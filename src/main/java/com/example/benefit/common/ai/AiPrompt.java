package com.example.benefit.common.ai;

/**
 * 한 번의 생성 요청. user에는 개인정보를 넣지 않는다(정책 원문, 일반화한 속성, 서류에서 찾은 정해 둔 낱말만).
 */
public record AiPrompt(String system, String user, AiEffort effort, long maxTokens) {

    public static final long DEFAULT_MAX_TOKENS = 16_000L;

    public AiPrompt(String system, String user, AiEffort effort) {
        this(system, user, effort, DEFAULT_MAX_TOKENS);
    }
}
