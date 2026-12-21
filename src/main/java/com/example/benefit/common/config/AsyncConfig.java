package com.example.benefit.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** AI 요약 생성·서류 검토·정책 수집처럼 응답을 기다리게 할 수 없는 작업은 Boot 기본 작업 실행기에서 돈다. */
/**
 * {@code @Async} 사용 (개인정보 내보내기 파일 생성 등). 실행기는 Spring Boot 기본 applicationTaskExecutor.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
