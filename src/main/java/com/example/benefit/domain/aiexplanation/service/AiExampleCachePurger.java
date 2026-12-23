package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.domain.aiexplanation.repository.AiExampleCacheRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 24시간이 지난 AI 생활 예시를 지운다(회원의 가구·소득 구간으로 만든 글이라 쓰지 않으면 남겨 두지 않는다). */
@Component
@RequiredArgsConstructor
class AiExampleCachePurger {

    private final AiExampleCacheRepository cacheRepository;
    private final Clock clock;

    @Scheduled(cron = "0 20 * * * *", zone = "Asia/Seoul")
    void purgeExpired() {
        cacheRepository.deleteExpired(LocalDateTime.now(clock));
    }
}
