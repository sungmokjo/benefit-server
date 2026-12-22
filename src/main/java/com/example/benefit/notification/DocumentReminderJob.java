package com.example.benefit.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 서류 준비 알림 주기 작업. 매일 10~20시 10분에 돈다(그날 안 보낸 것만). benefit.scheduler.enabled=false면 등록되지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "benefit.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DocumentReminderJob {

    private final DocumentReminderDispatcher dispatcher;
    private final Clock clock;

    public DocumentReminderJob(DocumentReminderDispatcher dispatcher, Clock clock) {
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    @Scheduled(cron = "0 10 10-20 * * *", zone = "Asia/Seoul")
    public void run() {
        dispatcher.dispatch(OffsetDateTime.now(clock));
    }
}
