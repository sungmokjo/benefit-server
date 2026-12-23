package com.example.benefit.common.config;

import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * {@code @Async} 사용 (서류 검토·정책 수집·개인정보 내보내기 파일 생성처럼 응답을 기다리게 할 수 없는 작업).
 * 실행기는 Spring Boot 기본 applicationTaskExecutor이고, 오래 걸리는 서류 검토와 AI 설명 만들기만 따로 둔다.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * 서류 검토용. 파일을 읽고 AI에 물어보느라 오래 걸릴 수 있어, 몰려도 판정 같은 다른 작업이 밀리지 않게 한다.
     * defaultCandidate=false라야 Spring Boot가 기본 실행기도 그대로 만든다.
     */
    @Bean(defaultCandidate = false)
    ThreadPoolTaskExecutor documentReviewExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.corePoolSize(2).maxPoolSize(2).threadNamePrefix("document-review-").build();
    }

    /** 정책 AI 설명 만들기용. 동시에 만드는 수가 스레드 수다. */
    @Bean(defaultCandidate = false)
    ThreadPoolTaskExecutor aiSummaryExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.corePoolSize(3).maxPoolSize(3).threadNamePrefix("ai-summary-").build();
    }
}
