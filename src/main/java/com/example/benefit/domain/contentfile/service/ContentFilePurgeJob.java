package com.example.benefit.domain.contentfile.service;

import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 24시간 동안 어디에도 연결되지 않은 파일을 지운다(API-138). benefit.scheduler.enabled=false면 등록되지 않는다. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "benefit.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
class ContentFilePurgeJob {

    private final ContentFileService contentFileService;

    @Scheduled(cron = "0 40 * * * *", zone = "Asia/Seoul")
    void purge() {
        List<Long> expired = contentFileService.findExpired();
        for (Long fileId : expired) {
            try {
                contentFileService.delete(fileId, AuditLogger.SCHEDULER);
            } catch (ApiException e) {
                log.info("Unlinked file {} was not purged: {}", fileId, e.errorCode()); // 그 사이 연결됐거나 이미 지워짐
            }
        }
    }
}
