package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.entity.RunStatus;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter;
import com.example.benefit.domain.collection.repository.CollectionRunRepository;
import com.example.benefit.domain.collection.repository.CollectionSourceStateRepository;
import com.example.benefit.domain.collection.repository.PolicyRawRepository;
import com.example.benefit.domain.policy.service.SourceHash;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 수집 실행. 원천 응답 원본을 해시로 중복 제거해 policy_raw에 쌓고(DAT-01 처리 로직 2),
 * 원천 어댑터가 정규화한 정책을 policies에 넣거나 고친다(처리 로직 3).
 * 응답 하나를 정규화하지 못하면 그 건만 건너뛰고, 하나도 정규화하지 못하면 응답 형식이 바뀐 것으로 보고 실패로 남긴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CollectionRunExecutor {

    private static final int MAX_ERROR_LENGTH = 1000;

    private final CollectionSourceStateRepository sourceStateRepository;
    private final CollectionRunRepository runRepository;
    private final PolicyRawRepository rawRepository;
    private final CollectedPolicyWriter policyWriter;
    private final Clock clock;

    @Async
    public void runAsync(PolicySourceAdapter adapter, String runId, RunMode mode, LocalDate since) {
        run(adapter, runId, mode, since);
    }

    /** 동기 실행(테스트·스케줄러 공용). 예외를 밖으로 던지지 않고 실행 결과로 남긴다. */
    public void run(PolicySourceAdapter adapter, String runId, RunMode mode, LocalDate since) {
        CollectionSource source = adapter.source();
        try {
            Tally tally = new Tally();
            LocalDateTime collectedAt = LocalDateTime.now(clock);
            adapter.fetch(mode, since, raw -> collect(adapter, runId, raw, collectedAt, tally));
            if (tally.unreadable > 0 && tally.unreadable == tally.fetched) {
                throw new IllegalStateException("원천 응답 " + tally.fetched + "건을 하나도 정책으로 바꾸지 못했어요(응답 형식 변경 의심)");
            }
            LocalDateTime now = LocalDateTime.now(clock);
            runRepository.finish(runId, RunStatus.SUCCEEDED, tally.fetched, tally.stored, null, now);
            sourceStateRepository.release(source, runId, true, now);
            log.info("Collection {} succeeded: fetched={}, stored={}, policies created={}, updated={}, unreadable={}",
                    runId, tally.fetched, tally.stored, tally.created, tally.updated, tally.unreadable);
        } catch (RuntimeException e) {
            LocalDateTime now = LocalDateTime.now(clock);
            String error = e.getClass().getSimpleName() + ": " + e.getMessage();
            runRepository.finish(runId, RunStatus.FAILED, null, null,
                    error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error, now);
            sourceStateRepository.release(source, runId, false, now);
            log.error("Collection {} failed", runId, e);
        }
    }

    private void collect(PolicySourceAdapter adapter, String runId, RawPolicy raw, LocalDateTime collectedAt, Tally tally) {
        CollectionSource source = adapter.source();
        tally.fetched++;
        if (rawRepository.insertIfNew(source, raw.sourceId(), runId, SourceHash.of(raw.payload()), raw.payload(), collectedAt)) {
            tally.stored++;
        }
        Optional<PolicyDraft> draft;
        try {
            draft = adapter.normalize(raw);
        } catch (RuntimeException e) {
            tally.unreadable++;
            log.warn("Collection {}: could not normalize {} {}: {}", runId, source, raw.sourceId(), e.toString());
            return;
        }
        draft.ifPresent(d -> {
            switch (policyWriter.upsert(source, raw.sourceId(), d)) {
                case CREATED -> tally.created++;
                case UPDATED -> tally.updated++;
                case UNCHANGED -> {
                }
            }
        });
    }

    private static final class Tally {
        int fetched;
        int stored;
        int created;
        int updated;
        int unreadable;
    }
}
