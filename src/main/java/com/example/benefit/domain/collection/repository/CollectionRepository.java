package com.example.benefit.domain.collection.repository;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.entity.RunStatus;
import com.example.benefit.domain.collection.entity.SourceStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CollectionRepository {

    private final JdbcClient jdbcClient;

    public Optional<SourceState> findSource(CollectionSource source) {
        return jdbcClient.sql("SELECT source_status, running_run_id, last_success_at FROM collection_sources WHERE source = :source")
                .param("source", source.name())
                .query(SourceState.class)
                .optional();
    }

    /** 잠금용. 호출한 트랜잭션이 끝날 때까지 이 원천 행을 잡는다. */
    public Optional<SourceState> findSourceForUpdate(CollectionSource source) {
        return jdbcClient.sql("""
                        SELECT source_status, running_run_id, last_success_at FROM collection_sources
                        WHERE source = :source FOR UPDATE
                        """)
                .param("source", source.name())
                .query(SourceState.class)
                .optional();
    }

    public Optional<LocalDateTime> findRunStartedAt(String runId) {
        return jdbcClient.sql("SELECT started_at FROM collection_runs WHERE run_id = :runId")
                .param("runId", runId)
                .query(LocalDateTime.class)
                .optional();
    }

    public boolean runExists(String runId) {
        return findRunStartedAt(runId).isPresent();
    }

    public void lock(CollectionSource source, String runId) {
        jdbcClient.sql("UPDATE collection_sources SET running_run_id = :runId WHERE source = :source")
                .param("source", source.name())
                .param("runId", runId)
                .update();
    }

    public void markStale(CollectionSource source) {
        jdbcClient.sql("UPDATE collection_sources SET source_status = 'STALE' WHERE source = :source AND source_status <> 'STOPPED'")
                .param("source", source.name())
                .update();
    }

    /** 수집이 끝나면 잠금을 풀고 상태를 남긴다. */
    public void release(CollectionSource source, String runId, boolean succeeded, LocalDateTime now) {
        jdbcClient.sql("""
                        UPDATE collection_sources
                        SET running_run_id = NULL,
                            source_status = CASE WHEN source_status = 'STOPPED' THEN 'STOPPED'
                                                 WHEN :succeeded THEN 'OK' ELSE 'STALE' END,
                            last_success_at = CASE WHEN :succeeded THEN :now ELSE last_success_at END
                        WHERE source = :source AND running_run_id = :runId
                        """)
                .param("source", source.name())
                .param("runId", runId)
                .param("succeeded", succeeded)
                .param("now", now)
                .update();
    }

    public void insertRun(String runId, CollectionSource source, RunMode mode, LocalDate since, String requestedBy,
                          LocalDateTime startedAt) {
        jdbcClient.sql("""
                        INSERT INTO collection_runs (run_id, source, run_mode, since_date, status, requested_by, started_at)
                        VALUES (:runId, :source, :mode, :since, 'RUNNING', :requestedBy, :startedAt)
                        """)
                .param("runId", runId)
                .param("source", source.name())
                .param("mode", mode.name())
                .param("since", since)
                .param("requestedBy", requestedBy)
                .param("startedAt", startedAt)
                .update();
    }

    public void finishRun(String runId, RunStatus status, Integer fetched, Integer stored, String error, LocalDateTime now) {
        jdbcClient.sql("""
                        UPDATE collection_runs
                        SET status = :status, finished_at = :now, fetched_count = :fetched, stored_count = :stored,
                            error_message = :error
                        WHERE run_id = :runId
                        """)
                .param("runId", runId)
                .param("status", status.name())
                .param("now", now)
                .param("fetched", fetched)
                .param("stored", stored)
                .param("error", error)
                .update();
    }

    /** 내용이 같은 응답이 이미 있으면 쌓지 않고 false. */
    public boolean insertRawIfNew(CollectionSource source, String sourceId, String runId, String contentHash, String payload,
                                  LocalDateTime collectedAt) {
        try {
            return jdbcClient.sql("""
                            INSERT INTO policy_raw (source, source_id, run_id, content_hash, payload, collected_at)
                            SELECT :source, :sourceId, :runId, :hash, :payload, :collectedAt FROM (SELECT 1 AS one) seed
                            WHERE NOT EXISTS (SELECT 1 FROM policy_raw
                                              WHERE source = :source AND source_id = :sourceId AND content_hash = :hash)
                            """)
                    .param("source", source.name())
                    .param("sourceId", sourceId)
                    .param("runId", runId)
                    .param("hash", contentHash)
                    .param("payload", payload)
                    .param("collectedAt", collectedAt)
                    .update() > 0;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    public record SourceState(SourceStatus sourceStatus, String runningRunId, LocalDateTime lastSuccessAt) {
    }
}
