package com.example.benefit.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * {@code @Async} 사용 (개인정보 내보내기 파일 생성 등). 실행기는 Spring Boot 기본 applicationTaskExecutor.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
