package com.example.benefit.common.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * AI 설명(AI-01~04)·서류 유형 분류(DOC-02)에 쓰는 Claude 설정. API 키는 설정 파일이 아니라 서버 환경 변수 ANTHROPIC_API_KEY로만 받는다.
 */
@ConfigurationProperties("benefit.ai")
public record AiProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("claude-opus-5-5") String model,
        @DefaultValue("60s") Duration timeout
) {
}
