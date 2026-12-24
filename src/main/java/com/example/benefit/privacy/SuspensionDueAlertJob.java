package com.example.benefit.privacy;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 처리 정지 요청의 기한 확인. 매일 09시에 돈다. benefit.scheduler.enabled=false면 등록되지 않는다. */
@Component
@ConditionalOnProperty(prefix = "benefit.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SuspensionDueAlertJob {

    private final SuspensionDueChecker checker;

    public SuspensionDueAlertJob(SuspensionDueChecker checker) {
        this.checker = checker;
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul")
    public void run() {
        checker.check();
    }
}
