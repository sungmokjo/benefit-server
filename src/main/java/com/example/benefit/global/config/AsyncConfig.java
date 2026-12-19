package com.example.benefit.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** AI 요약 생성·서류 검토·정책 수집처럼 응답을 기다리게 할 수 없는 작업은 Boot 기본 작업 실행기에서 돈다. */
@Configuration
@EnableAsync
public class AsyncConfig {
}
