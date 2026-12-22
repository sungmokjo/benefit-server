package com.example.benefit.domain.collection.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("benefit.collection")
public record CollectionProperties(
        @DefaultValue Schedule schedule,
        @DefaultValue Retry retry,
        /* 이보다 오래 RUNNING이면 서버가 중간에 멈춘 것으로 보고 잠금을 푼다 */
        @DefaultValue("6h") Duration staleLockAfter
) {

    public record Schedule(@DefaultValue("true") boolean enabled, @DefaultValue("0 0 3 * * *") String cron) {
    }

    /** 원천 상태 확인 재시도. 대기 시간은 initialBackoff에서 매번 두 배. */
    public record Retry(@DefaultValue("3") int maxAttempts, @DefaultValue("1s") Duration initialBackoff) {
    }
}
