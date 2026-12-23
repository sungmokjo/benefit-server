package com.example.benefit.domain.collection.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.domain.collection.dto.CollectionRunRequest;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 어댑터가 있는 원천을 증분 수집하고(DAT-01), 인증키 만료일을 확인한다.
 * 응답 형식 변경으로 멈춘(STOPPED) 원천은 건너뛴다(운영자가 고친 뒤 수동 수집으로 다시 시작).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "benefit.collection.schedule.enabled", havingValue = "true", matchIfMissing = true)
class CollectionScheduler {
    static final String ACTOR = "system:scheduler";

    private final CollectionRunService collectionRunService;
    private final CollectionKeyMonitor keyMonitor;

    @Scheduled(cron = "${benefit.collection.schedule.cron:0 0 3 * * *}", zone = "Asia/Seoul")
    void collectDaily() {
        for (CollectionSource source : collectionRunService.configuredSources()) {
            if (collectionRunService.stopped(source)) {
                log.warn("Scheduled collection of {} skipped: stopped after a response format change", source);
                continue;
            }
            try {
                collectionRunService.start(source.name(), new CollectionRunRequest(RunMode.INCREMENTAL, null), ACTOR);
            } catch (ApiException e) {
                log.warn("Scheduled collection of {} skipped: {}", source, e.errorCode());
            }
        }
    }

    @Scheduled(cron = "${benefit.collection.schedule.key-check-cron:0 0 9 * * *}", zone = "Asia/Seoul")
    void checkKeyExpiry() {
        keyMonitor.checkExpiry();
    }
}
