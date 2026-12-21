package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.entity.RunStatus;
import com.example.benefit.domain.collection.repository.CollectionRunRepository;
import com.example.benefit.domain.collection.repository.CollectionSourceStateRepository;
import com.example.benefit.domain.collection.repository.PolicyRawRepository;
import com.example.benefit.domain.policy.service.SourceHash;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 수집 실행. 원천 응답 원본을 해시로 중복 제거해 policy_raw에 쌓는다.
 * 정책 테이블로의 정규화(DAT-01 처리 로직 2~4)는 원천별 응답 형식이 정해진 뒤 붙인다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CollectionRunExecutor {

    private static final int MAX_ERROR_LENGTH = 1000;

    private final CollectionSourceStateRepository sourceStateRepository;
    private final CollectionRunRepository runRepository;
    private final PolicyRawRepository rawRepository;
    private final Clock clock;

    @Async
    public void runAsync(PolicySourceAdapter adapter, String runId, RunMode mode, LocalDate since) {
        run(adapter, runId, mode, since);
    }

    /** 동기 실행(테스트·스케줄러 공용). 예외를 밖으로 던지지 않고 실행 결과로 남긴다. */
    public void run(PolicySourceAdapter adapter, String runId, RunMode mode, LocalDate since) {
        CollectionSource source = adapter.source();
        try {
            List<RawPolicy> fetched = adapter.fetch(mode, since);
            LocalDateTime collectedAt = LocalDateTime.now(clock);
            int stored = 0;
            for (RawPolicy raw : fetched) {
                if (rawRepository.insertIfNew(source, raw.sourceId(), runId, SourceHash.of(raw.payload()),
                        raw.payload(), collectedAt)) {
                    stored++;
                }
            }
            LocalDateTime now = LocalDateTime.now(clock);
            runRepository.finish(runId, RunStatus.SUCCEEDED, fetched.size(), stored, null, now);
            sourceStateRepository.release(source, runId, true, now);
            log.info("Collection {} succeeded: fetched={}, stored={}", runId, fetched.size(), stored);
        } catch (RuntimeException e) {
            LocalDateTime now = LocalDateTime.now(clock);
            String error = e.getClass().getSimpleName() + ": " + e.getMessage();
            runRepository.finish(runId, RunStatus.FAILED, null, null,
                    error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error, now);
            sourceStateRepository.release(source, runId, false, now);
            log.error("Collection {} failed", runId, e);
        }
    }
}
