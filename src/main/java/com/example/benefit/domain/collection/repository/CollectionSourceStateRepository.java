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

    /** 이 실행이 쥔 잠금을 풀고 상태를 남긴다. 멈춘(STOPPED) 원천은 그대로 둔다(형식 변경을 고치기 전 수동 수집이 다른 이유로 실패한 경우). */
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

    /** 성공한 실행의 잠금을 풀고 OK로 둔다. 멈췄던 원천도 운영자가 고친 뒤 수동 수집이 성공하면 다시 OK가 된다. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CollectionSourceState s
               SET s.runningRunId = NULL,
                   s.lastSuccessAt = :now,
                   s.sourceStatus = :status
             WHERE s.source = :source AND s.runningRunId = :runId
            """)
    void unlockAfterSuccess(@Param("source") CollectionSource source, @Param("runId") String runId,
                            @Param("status") SourceStatus status, @Param("now") LocalDateTime now);

    /** 응답 형식이 바뀌어 이 실행이 원천 수집을 멈춘다(잠금을 풀고 STOPPED). */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CollectionSourceState s SET s.runningRunId = NULL, s.sourceStatus = :stopped
             WHERE s.source = :source AND s.runningRunId = :runId
            """)
    void unlockAndStop(@Param("source") CollectionSource source, @Param("runId") String runId,
                       @Param("stopped") SourceStatus stopped);

    /** 수집 실행 전(상태 확인)에 응답 형식 변경을 알았을 때. */
    default void markStopped(CollectionSource source) {
        changeStatusUnlessStopped(source, SourceStatus.STOPPED, SourceStatus.STOPPED);
    }

    default void markStale(CollectionSource source) {
        changeStatusUnlessStopped(source, SourceStatus.STALE, SourceStatus.STOPPED);
    }

    /** 수집이 끝나면 잠금을 풀고 상태를 남긴다. */
    default void release(CollectionSource source, String runId, boolean succeeded, LocalDateTime now) {
        if (succeeded) {
            unlockAfterSuccess(source, runId, SourceStatus.OK, now);
        } else {
            unlock(source, runId, SourceStatus.STALE, SourceStatus.STOPPED);
        }
    }

    /** 응답 형식 변경으로 수집을 멈춘다. 매일 수집에서 빠지고 운영자의 수동 수집으로만 다시 돈다. */
    default void stop(CollectionSource source, String runId) {
        unlockAndStop(source, runId, SourceStatus.STOPPED);
    }
}
