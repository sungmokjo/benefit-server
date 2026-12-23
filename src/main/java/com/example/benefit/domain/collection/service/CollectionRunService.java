package com.example.benefit.domain.collection.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.domain.collection.dto.CollectionRunListResponse;
import com.example.benefit.domain.collection.dto.CollectionRunRequest;
import com.example.benefit.domain.collection.dto.CollectionRunResponse;
import com.example.benefit.domain.collection.entity.CollectionRun;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.CollectionSourceState;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.entity.RunStatus;
import com.example.benefit.domain.collection.entity.SourceStatus;
import com.example.benefit.domain.collection.repository.CollectionRunRepository;
import com.example.benefit.domain.collection.repository.CollectionSourceStateRepository;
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
 * 실제 수집은 커밋 뒤 비동기로 돈다. 응답 형식 변경으로 멈춘(STOPPED) 원천은 매일 수집에서 빠지지만,
 * 운영자가 어댑터를 고친 뒤 수동으로 돌릴 수 있고 성공하면 다시 OK가 된다.
 */
@Slf4j
@Service
public class CollectionRunService {

    private static final DateTimeFormatter RUN_ID_TIME = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm");
    /** 서버가 수집 중에 멈춰 끝을 남기지 못한 실행의 실패 이유 */
    private static final String INTERRUPTED = "중단된 수집(잠금 만료)";

    private final Map<CollectionSource, PolicySourceAdapter> adapters;
    private final CollectionSourceStateRepository sourceStateRepository;
    private final CollectionRunRepository runRepository;
    private final CollectionRunExecutor executor;
    private final AuditLogger auditLogger;
    private final CollectionAlerts alerts;
    private final CollectionProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public CollectionRunService(List<PolicySourceAdapter> adapters, CollectionSourceStateRepository sourceStateRepository,
                                CollectionRunRepository runRepository,
                                CollectionRunExecutor executor, AuditLogger auditLogger, CollectionAlerts alerts,
                                CollectionProperties properties,
                                PlatformTransactionManager transactionManager, Clock clock) {
        this.adapters = adapters.stream()
                .filter(PolicySourceAdapter::enabled)
                .collect(Collectors.toMap(PolicySourceAdapter::source, Function.identity()));
        this.sourceStateRepository = sourceStateRepository;
        this.runRepository = runRepository;
        this.executor = executor;
        this.auditLogger = auditLogger;
        this.alerts = alerts;
        this.properties = properties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public CollectionRunResponse start(String rawSource, CollectionRunRequest request, String actor) {
        CollectionSource source = parseSource(rawSource);
        if (request.since() != null && request.since().isAfter(LocalDate.now(clock))) {
            throw ApiException.invalidField("since", FieldErrorReason.RANGE, "미래 날짜부터는 수집할 수 없어요");
        }
        CollectionSourceState state = sourceStateRepository.findById(source)
                .orElseThrow(() -> ApiException.invalidField("source", FieldErrorReason.FORMAT, "수집할 수 없는 원천이에요"));
        if (isLockHeld(state)) {
            throw new ApiException(ErrorCode.COLLECTION_RUNNING);
        }
        PolicySourceAdapter adapter = adapters.get(source);
        if (adapter == null) {
            log.warn("No collection adapter is configured for {}", source);
            throw new ApiException(ErrorCode.EXTERNAL_API_FAILED);
        }
        if (!healthy(adapter)) {
            sourceStateRepository.markStale(source);
            throw new ApiException(ErrorCode.EXTERNAL_API_FAILED);
        }

        RunMode mode = request.mode();
        LocalDate since = mode == RunMode.FULL ? null
                : request.since() != null ? request.since()
                : Optional.ofNullable(state.getLastSuccessAt()).map(LocalDateTime::toLocalDate).orElse(null);
        String runId = transactionTemplate.execute(status -> lockAndRecord(source, mode, since, actor));
        afterCommit(() -> executor.runAsync(adapter, runId, mode, since));
        return new CollectionRunResponse(runId, RunStatus.RUNNING);
    }

    /** 최근 수집 실행. 잠금이 풀릴 만큼 오래된 RUNNING은 다음 수집이 실패로 정리할 실행이라, 끝나길 계속 기다리지 않게 실패로 보여 준다. */
    public CollectionRunListResponse recentRuns() {
        return new CollectionRunListResponse(runRepository.findTop20ByOrderByStartedAtDescRunIdDesc().stream()
                .map(run -> run.getStatus() == RunStatus.RUNNING && !holdsLock(run.getStartedAt())
                        ? CollectionRunListResponse.Item.interrupted(run, INTERRUPTED)
                        : CollectionRunListResponse.Item.from(run))
                .toList());
    }

    private String lockAndRecord(CollectionSource source, RunMode mode, LocalDate since, String actor) {
        CollectionSourceState locked = sourceStateRepository.findForUpdate(source).orElseThrow();
        if (isLockHeld(locked)) {
            throw new ApiException(ErrorCode.COLLECTION_RUNNING);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (locked.getRunningRunId() != null) {
            // 서버가 수집 중에 멈춰 풀리지 않은 잠금
            runRepository.finish(locked.getRunningRunId(), RunStatus.FAILED, null, null, INTERRUPTED, now);
        }
        String runId = newRunId(source, now);
        runRepository.save(CollectionRun.start(runId, source, mode, since, actor, now));
        sourceStateRepository.lock(source, runId);
        auditLogger.log(actor, AuditAction.COLLECTION_RUN, "COLLECTION_SOURCE", source.name(),
                "runId=" + runId + ", mode=" + mode + ", since=" + since);
        return runId;
    }

    private boolean isLockHeld(CollectionSourceState state) {
        if (state.getRunningRunId() == null) {
            return false;
        }
        return runRepository.findStartedAt(state.getRunningRunId())
                .map(this::holdsLock)
                .orElse(false);
    }

    /** 이때 시작한 실행의 잠금이 아직 유효한지. */
    private boolean holdsLock(LocalDateTime startedAt) {
        return startedAt.isAfter(LocalDateTime.now(clock).minus(properties.staleLockAfter()));
    }

    /** 지수 백오프로 재시도한다. 인증키 거부·응답 형식 변경이면 재시도하지 않고 운영 경보를 남긴다(형식 변경이면 수집도 멈춘다). */
    private boolean healthy(PolicySourceAdapter adapter) {
        Duration backoff = properties.retry().initialBackoff();
        int attempts = Math.max(1, properties.retry().maxAttempts());
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                adapter.healthCheck();
                return true;
            } catch (SourceKeyException e) {
                log.warn("Health check of {} failed: {}", adapter.source(), e.getMessage());
                alerts.keyRejected(adapter.source(), e.getMessage());
                return false;
            } catch (SourceFormatException e) {
                log.warn("Health check of {} failed: {}", adapter.source(), e.getMessage());
                sourceStateRepository.markStopped(adapter.source());
                alerts.stopped(adapter.source(), null, e.getMessage());
                return false;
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
        for (int suffix = 2; runRepository.existsById(runId); suffix++) {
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
        throw ApiException.invalidField("source", FieldErrorReason.FORMAT, "수집할 수 없는 원천이에요");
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

    /** 스케줄러용: 응답 형식 변경으로 멈춘 원천인지. */
    boolean stopped(CollectionSource source) {
        return sourceStateRepository.findById(source)
                .map(state -> state.getSourceStatus() == SourceStatus.STOPPED)
                .orElse(false);
    }

    /** 스케줄러용: 어댑터가 있는 원천. */
    List<CollectionSource> configuredSources() {
        return adapters.keySet().stream().sorted().toList();
    }
}
