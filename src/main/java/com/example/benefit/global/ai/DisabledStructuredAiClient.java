package com.example.benefit.global.ai;

/** benefit.ai.enabled=false일 때. 모든 AI 블록이 LLM_UNAVAILABLE 대체 응답이 된다. */
class DisabledStructuredAiClient implements StructuredAiClient {

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public <T> T generate(AiPrompt prompt, Class<T> outputType) {
        throw new AiUnavailableException("AI is disabled (benefit.ai.enabled=false)");
    }
}
