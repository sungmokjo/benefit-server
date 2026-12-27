package com.example.benefit.common.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * AI 설명(AI-01~04)·서류 유형 분류(DOC-02)에 쓰는 AI 설정. API 키는 설정 파일이 아니라 서버 환경 변수로만 받는다.
 *
 * @param provider                    AI를 부르는 곳
 * @param model                       Claude 모델. Groq 모델은 {@link GroqProperties}
 * @param dailySummaryLimit           하루에 새로 만드는 정책 설명 수(서비스 전체. 미리 만드는 것까지)
 * @param dailySummaryPrepareLimit    그중 아무도 열지 않았는데 미리 만드는 수. 0이면 미리 만들지 않는다
 * @param dailyExampleLimitPerMember  하루에 새로 만드는 생활 예시 수(회원 한 명)
 * @param dailyDocumentLimitPerMember 하루에 AI로 종류를 알아보는 서류 수(회원 한 명)
 */
@ConfigurationProperties("benefit.ai")
public record AiProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("claude") AiProvider provider,
        @DefaultValue("claude-opus-5-5") String model,
        @DefaultValue("60s") Duration timeout,
        @DefaultValue("100") int dailySummaryLimit,
        @DefaultValue("20") int dailySummaryPrepareLimit,
        @DefaultValue("20") int dailyExampleLimitPerMember,
        @DefaultValue("20") int dailyDocumentLimitPerMember
) {

    /** AI를 부르지 않고 정책 원문으로 AI 칸을 채우는지. */
    public boolean mock() {
        return enabled && provider == AiProvider.MOCK;
    }
}
