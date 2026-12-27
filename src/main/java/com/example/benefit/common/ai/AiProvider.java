package com.example.benefit.common.ai;

/** AI를 부르는 곳. 환경 변수 AI_PROVIDER로 고른다. */
public enum AiProvider {
    /** Anthropic Claude(유료). ANTHROPIC_API_KEY */
    CLAUDE,
    /** Groq이 돌려 주는 공개 모델(무료 한도 있음). GROQ_API_KEY */
    GROQ,
    /** AI를 부르지 않고 정책 원문으로 만든 예시를 보여준다. 키가 없을 때 화면을 확인하는 용도 */
    MOCK
}
