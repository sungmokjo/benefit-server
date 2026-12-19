package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.dto.CollectionRunRequest;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.global.error.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 하루 한 번 어댑터가 있는 원천을 증분 수집한다(DAT-01). */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "benefit.collection.schedule.enabled", havingValue = "true", matchIfMissing = true)
class CollectionScheduler {

    static final String ACTOR = "system:scheduler";

    private final CollectionRunService collectionRunService;

    @Scheduled(cron = "${benefit.collection.schedule.cron:0 0 3 * * *}", zone = "Asia/Seoul")
    void collectDaily() {
        for (CollectionSource source : collectionRunService.configuredSources()) {
            try {
                collectionRunService.start(source.name(), new CollectionRunRequest(RunMode.INCREMENTAL, null), ACTOR);
            } catch (BusinessException e) {
                log.warn("Scheduled collection of {} skipped: {}", source, e.getErrorCode());
            }
        }
    }
}
