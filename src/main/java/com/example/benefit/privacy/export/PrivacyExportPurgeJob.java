package com.example.benefit.privacy.export;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 기한(준비 후 24시간)이 지난 내보내기 파일을 매시간 지운다 (API-024). 요청 기록·상태는 남긴다.
 * benefit.scheduler.enabled=false면 등록되지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "benefit.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PrivacyExportPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(PrivacyExportPurgeJob.class);

    private final PrivacyExportRepository repository;
    private final Clock clock;

    public PrivacyExportPurgeJob(PrivacyExportRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Scheduled(cron = "0 30 * * * *", zone = "Asia/Seoul")
    public void run() {
        int purged = repository.purgeExpired(OffsetDateTime.now(clock));
        if (purged > 0) {
            log.info("Expired privacy exports purged count={}", purged);
        }
    }
}
