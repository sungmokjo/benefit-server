package com.example.benefit.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 새 맞춤 정책 알림 주기 작업. 매일 10~20시 정각(5분)에 돈다 — 야간에는 보내지 않는다.
 * 묶음(DAILY·WEEKLY)은 하루·한 주에 한 번만 나간다. benefit.scheduler.enabled=false면 등록되지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "benefit.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class NewMatchAlertJob {

    private final NewMatchAlertDispatcher dispatcher;
    private final Clock clock;

    public NewMatchAlertJob(NewMatchAlertDispatcher dispatcher, Clock clock) {
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    @Scheduled(cron = "0 5 10-20 * * *", zone = "Asia/Seoul")
    public void run() {
        dispatcher.dispatch(OffsetDateTime.now(clock));
    }
}
