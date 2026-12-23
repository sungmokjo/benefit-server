package com.example.benefit.common.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Groq 설정.
 *
 * @param apiKey          Groq Console에서 만든 키
 * @param model           형식을 보장하는 출력(strict)을 지원하는 모델이어야 한다
 * @param baseUrl         API 주소
 * @param maxOutputTokens 한 번에 받는 글의 상한(생각하는 데 쓰는 것까지). 무료 한도가 분당 8,000토큰이라 원문 몫을 남긴다
 */
@ConfigurationProperties("benefit.ai.groq")
record GroqProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("openai/gpt-oss-120b") String model,
        @DefaultValue("https://api.groq.com/openai/v1") String baseUrl,
        @DefaultValue("4000") long maxOutputTokens
) {

    GroqProperties {
        apiKey = apiKey.strip();
    }

    /** 키가 로그에 찍히지 않게 한다. */
    @Override
    public String toString() {
        return "GroqProperties[model=" + model + ", baseUrl=" + baseUrl + "]";
    }
}
