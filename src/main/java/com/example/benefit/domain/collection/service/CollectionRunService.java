package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.dto.CollectionRunRequest;
import com.example.benefit.domain.collection.dto.CollectionRunResponse;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.entity.RunStatus;
import com.example.benefit.domain.collection.entity.SourceStatus;
import com.example.benefit.domain.collection.repository.CollectionRepository;
import com.example.benefit.domain.collection.repository.CollectionRepository.SourceState;
import com.example.benefit.global.audit.AuditAction;
import com.example.benefit.global.audit.AuditLogger;
import com.example.benefit.global.error.BusinessException;
import com.example.benefit.global.error.ErrorCode;
import com.example.benefit.global.error.FieldErrorDetail;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 수동 수집 실행(DAT-01, API-083). 원천 상태 확인(재시도)은 DB 잠금 없이 하고, 잠금·실행 기록·감사 로그는 짧은 트랜잭션으로 묶는다.
 * 실제 수집은 커밋 뒤 비동기로 돈다.
 */
@Slf4j
@Service
public class CollectionRunService {

    private static final DateTimeFormatter RUN_ID_TIME = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm");

    private final Map<CollectionSource, PolicySourceAdapter> adapters;
    private final CollectionRepository collectionRepository;
    private final CollectionRunExecutor executor;
    private final AuditLogger auditLogger;
    private final CollectionProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public CollectionRunService(List<PolicySourceAdapter> adapters, CollectionRepository collectionRepository,
                                CollectionRunExecutor executor, AuditLogger auditLogger, CollectionProperties properties,
                                PlatformTransactionManager transactionManager, Clock clock) {
        this.adapters = adapters.stream().collect(Collectors.toMap(PolicySourceAdapter::source, Function.identity()));
        this.collectionRepository = collectionRepository;
        this.executor = executor;
        this.auditLogger = auditLogger;
        this.properties = properties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public CollectionRunResponse start(String rawSource, CollectionRunRequest request, String actor) {
        CollectionSource source = parseSource(rawSource);
        if (request.since() != null && request.since().isAfter(LocalDate.now(clock))) {
            throw BusinessException.invalidField("since", FieldErrorDetail.RANGE, "미래 날짜부터는 수집할 수 없어요");
        }
        SourceState state = collectionRepository.findSource(source)
                .orElseThrow(() -> BusinessException.invalidField("source", FieldErrorDetail.FORMAT, "수집할 수 없는 원천이에요"));
        if (state.sourceStatus() == SourceStatus.STOPPED) {
            throw BusinessException.invalidField("source", FieldErrorDetail.FORMAT, "운영자가 중지한 원천이에요");
        }
        if (isLockHeld(state)) {
            throw new BusinessException(ErrorCode.COLLECTION_RUNNING);
        }
        PolicySourceAdapter adapter = adapters.get(source);
        if (adapter == null) {
            log.warn("No collection adapter is configured for {}", source);
            throw new BusinessException(ErrorCode.EXTERNAL_API_FAILED);
        }
        if (!healthy(adapter)) {
            collectionRepository.markStale(source);
            throw new BusinessException(ErrorCode.EXTERNAL_API_FAILED);
        }

        RunMode mode = request.mode();
        LocalDate since = mode == RunMode.FULL ? null
                : request.since() != null ? request.since()
                : Optional.ofNullable(state.lastSuccessAt()).map(LocalDateTime::toLocalDate).orElse(null);
        String runId = transactionTemplate.execute(status -> lockAndRecord(source, mode, since, actor));
        afterCommit(() -> executor.runAsync(adapter, runId, mode, since));
        return new CollectionRunResponse(runId, RunStatus.RUNNING);
    }

    private String lockAndRecord(CollectionSource source, RunMode mode, LocalDate since, String actor) {
        SourceState locked = collectionRepository.findSourceForUpdate(source).orElseThrow();
        if (isLockHeld(locked)) {
            throw new BusinessException(ErrorCode.COLLECTION_RUNNING);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (locked.runningRunId() != null) {
            // 서버가 수집 중에 멈춰 풀리지 않은 잠금
            collectionRepository.finishRun(locked.runningRunId(), RunStatus.FAILED, null, null, "중단된 수집(잠금 만료)", now);
        }
        String runId = newRunId(source, now);
        collectionRepository.insertRun(runId, source, mode, since, actor, now);
        collectionRepository.lock(source, runId);
        auditLogger.log(actor, AuditAction.COLLECTION_RUN, "COLLECTION_SOURCE", source.name(),
                "runId=" + runId + ", mode=" + mode + ", since=" + since);
        return runId;
    }

    private boolean isLockHeld(SourceState state) {
        if (state.runningRunId() == null) {
            return false;
        }
        LocalDateTime staleBefore = LocalDateTime.now(clock).minus(properties.staleLockAfter());
        return collectionRepository.findRunStartedAt(state.runningRunId())
                .map(startedAt -> startedAt.isAfter(staleBefore))
                .orElse(false);
    }

    /** 지수 백오프로 재시도한다. */
    private boolean healthy(PolicySourceAdapter adapter) {
        Duration backoff = properties.retry().initialBackoff();
        int attempts = Math.max(1, properties.retry().maxAttempts());
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                adapter.healthCheck();
                return true;
            } catch (RuntimeException e) {
                log.warn("Health check of {} failed (attempt {}/{}): {}", adapter.source(), attempt, attempts, e.getMessage());
                if (attempt < attempts) {
                    sleep(backoff);
                    backoff = backoff.multipliedBy(2);
                }
            }
        }
        return false;
    }

    private String newRunId(CollectionSource source, LocalDateTime now) {
        String base = "run_" + source + "_" + now.format(RUN_ID_TIME);
        String runId = base;
        for (int suffix = 2; collectionRepository.runExists(runId); suffix++) {
            runId = base + "_" + suffix;
        }
        return runId;
    }

    static CollectionSource parseSource(String raw) {
        try {
            CollectionSource source = CollectionSource.valueOf(raw);
            if (source != CollectionSource.MANUAL) {
                return source;
            }
        } catch (IllegalArgumentException e) {
            // 아래에서 400
        }
        throw BusinessException.invalidField("source", FieldErrorDetail.FORMAT, "수집할 수 없는 원천이에요");
    }

    /** 바깥 트랜잭션 안에서 불렸으면 그 커밋 뒤에 돌린다(잠금·실행 기록이 보인 뒤 수집이 시작되도록). */
    private static void afterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }

    private static void sleep(Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            return;
        }
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 스케줄러용: 어댑터가 있는 원천. */
    List<CollectionSource> configuredSources() {
        return adapters.keySet().stream().sorted().toList();
    }
}
