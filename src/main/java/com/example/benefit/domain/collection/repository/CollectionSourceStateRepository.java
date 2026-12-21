package com.example.benefit.domain.collection.repository;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.CollectionSourceState;
import com.example.benefit.domain.collection.entity.SourceStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** 상태·잠금은 조건을 건 수정 쿼리로 바꿔, 동시에 들어온 실행이 서로의 잠금을 덮어쓰지 않게 한다. */
public interface CollectionSourceStateRepository extends Repository<CollectionSourceState, CollectionSource> {

    Optional<CollectionSourceState> findById(CollectionSource source);

    /** 잠금용. 호출한 트랜잭션이 끝날 때까지 이 원천 행을 잡는다(SELECT ... FOR UPDATE). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM CollectionSourceState s WHERE s.source = :source")
    Optional<CollectionSourceState> findForUpdate(@Param("source") CollectionSource source);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE CollectionSourceState s SET s.runningRunId = :runId WHERE s.source = :source")
    void lock(@Param("source") CollectionSource source, @Param("runId") String runId);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CollectionSourceState s SET s.sourceStatus = :status
             WHERE s.source = :source AND s.sourceStatus <> :stopped
            """)
    void changeStatusUnlessStopped(@Param("source") CollectionSource source, @Param("status") SourceStatus status,
                                   @Param("stopped") SourceStatus stopped);

    /** 이 실행이 쥔 잠금을 풀고 상태를 남긴다. 운영자가 중지한 원천은 중지 상태를 그대로 둔다. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CollectionSourceState s
               SET s.runningRunId = NULL,
                   s.sourceStatus = CASE WHEN s.sourceStatus = :stopped THEN s.sourceStatus ELSE :status END
             WHERE s.source = :source AND s.runningRunId = :runId
            """)
    void unlock(@Param("source") CollectionSource source, @Param("runId") String runId,
                @Param("status") SourceStatus status, @Param("stopped") SourceStatus stopped);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CollectionSourceState s
               SET s.runningRunId = NULL,
                   s.lastSuccessAt = :now,
                   s.sourceStatus = CASE WHEN s.sourceStatus = :stopped THEN s.sourceStatus ELSE :status END
             WHERE s.source = :source AND s.runningRunId = :runId
            """)
    void unlockAfterSuccess(@Param("source") CollectionSource source, @Param("runId") String runId,
                            @Param("status") SourceStatus status, @Param("stopped") SourceStatus stopped,
                            @Param("now") LocalDateTime now);

    default void markStale(CollectionSource source) {
        changeStatusUnlessStopped(source, SourceStatus.STALE, SourceStatus.STOPPED);
    }

    /** 수집이 끝나면 잠금을 풀고 상태를 남긴다. */
    default void release(CollectionSource source, String runId, boolean succeeded, LocalDateTime now) {
        if (succeeded) {
            unlockAfterSuccess(source, runId, SourceStatus.OK, SourceStatus.STOPPED, now);
        } else {
            unlock(source, runId, SourceStatus.STALE, SourceStatus.STOPPED);
        }
    }
}
