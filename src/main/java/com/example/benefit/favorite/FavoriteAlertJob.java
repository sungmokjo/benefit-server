package com.example.benefit.favorite;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 관심 정책 알림 주기 작업. 매일 10~20시 정각마다 돌아 오늘 보낼 알림 중 아직 안 보낸 것을 넣는다.
 * 10시에 서버가 잠깐 멈춰 있어도 그날 안에는 보내지고, 야간(21~8시)에는 돌지 않는다.
 * benefit.scheduler.enabled=false면 등록되지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "benefit.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FavoriteAlertJob {

    private final FavoriteAlertDispatcher dispatcher;
    private final Clock clock;

    public FavoriteAlertJob(FavoriteAlertDispatcher dispatcher, Clock clock) {
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 10-20 * * *", zone = "Asia/Seoul")
    public void run() {
        dispatcher.dispatch(OffsetDateTime.now(clock));
    }
}
