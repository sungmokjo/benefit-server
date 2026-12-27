package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface EligibilityJobRepository extends Repository<EligibilityJob, String> {

    /** 아직 끝나지 않은 작업 상태. */
    List<JobStatus> ACTIVE_STATUSES = List.of(JobStatus.QUEUED, JobStatus.RUNNING);

    EligibilityJob save(EligibilityJob job);

    void delete(EligibilityJob job);

    Optional<EligibilityJob> findById(String jobId);

    Optional<EligibilityJob> findFirstByMemberIdAndStatusOrderByRequestedAtDesc(Long memberId, JobStatus status);

    List<EligibilityJob> findByStatusOrderByRequestedAtAsc(JobStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<EligibilityJob> findByMemberIdAndStatusInOrderByRequestedAtAsc(Long memberId, Collection<JobStatus> statuses);

    /**
     * 대기 → 실행 중 → 끝난 작업 순. 요청 시각은 초 단위라, 같은 초면 더 새로운 입력으로 판정한 것을 앞에 둔다. '모름'으로 답하면
     * 입력은 그대로라, 그다음은 나중에 끝난 것이다(한 회원의 판정은 하나씩 차례로 돈다).
     */
    @Query("""
            SELECT j FROM EligibilityJob j
             WHERE j.memberId = :memberId
             ORDER BY CASE WHEN j.status = :queued THEN 0 WHEN j.status = :running THEN 1 ELSE 2 END,
                      j.requestedAt DESC, j.inputChangedAt DESC, j.finishedAt DESC
            """)
    List<EligibilityJob> findActiveFirst(@Param("memberId") Long memberId, @Param("queued") JobStatus queued,
                                         @Param("running") JobStatus running, Pageable pageable);

    /** 마지막으로 판정을 마친 시각. */
    @Query("SELECT MAX(j.finishedAt) FROM EligibilityJob j WHERE j.memberId = :memberId AND j.status = :done")
    Optional<LocalDateTime> findLastFinishedAt(@Param("memberId") Long memberId, @Param("done") JobStatus done);

    @Transactional
    @Modifying
    @Query("""
            UPDATE EligibilityJob j SET j.triggerReason = :reason, j.requestedAt = :now
             WHERE j.jobId = :jobId AND j.status = :queued
            """)
    int changeRequest(@Param("jobId") String jobId, @Param("reason") String triggerReason, @Param("now") LocalDateTime now,
                      @Param("queued") JobStatus queued);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE EligibilityJob j SET j.status = :to, j.processedCount = 0 WHERE j.status = :from")
    int changeStatus(@Param("from") JobStatus from, @Param("to") JobStatus to);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE EligibilityJob j SET j.processedCount = :processed, j.totalCount = :total WHERE j.jobId = :jobId")
    int changeProgress(@Param("jobId") String jobId, @Param("processed") int processedCount, @Param("total") int totalCount);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE EligibilityJob j SET j.status = :status, j.processedCount = :processed, j.finishedAt = :finishedAt
             WHERE j.jobId = :jobId
            """)
    void finish(@Param("jobId") String jobId, @Param("status") JobStatus status, @Param("processed") int processedCount,
                @Param("finishedAt") LocalDateTime finishedAt);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM EligibilityJob j WHERE j.memberId = :memberId AND j.status = :status")
    int deleteByStatus(@Param("memberId") Long memberId, @Param("status") JobStatus status);

    /** 실행 중인 작업을 지운다. 돌고 있는 판정은 저장하려던 결과를 되돌리고 멈춘다. */
    default void deleteRunning(Long memberId) {
        deleteByStatus(memberId, JobStatus.RUNNING);
    }

    /** 최근 작업. 진행 중인 작업이 있으면 그것. */
    default Optional<EligibilityJob> findLatest(Long memberId) {
        return findActiveFirst(memberId, JobStatus.QUEUED, JobStatus.RUNNING, PageRequest.of(0, 1)).stream().findFirst();
    }

    default Optional<LocalDateTime> findLastFinishedAt(Long memberId) {
        return findLastFinishedAt(memberId, JobStatus.DONE);
    }

    /** 아직 끝나지 않은 작업. 대기 중인 것과 실행 중인 것이 함께 있으면 대기 중인 것. */
    default Optional<EligibilityJob> findActive(Long memberId) {
        return findLatest(memberId).filter(job -> ACTIVE_STATUSES.contains(job.getStatus()));
    }

    /** 아직 시작하지 않은 작업. */
    default Optional<EligibilityJob> findQueued(Long memberId) {
        return findFirstByMemberIdAndStatusOrderByRequestedAtDesc(memberId, JobStatus.QUEUED);
    }

    default List<EligibilityJob> findAllQueued() {
        return findByStatusOrderByRequestedAtAsc(JobStatus.QUEUED);
    }

    /** 끝나지 않은 작업을 요청 순으로, 이 트랜잭션이 끝날 때까지 잠그고 읽는다. */
    default List<EligibilityJob> lockActive(Long memberId) {
        return findByMemberIdAndStatusInOrderByRequestedAtAsc(memberId, ACTIVE_STATUSES);
    }

    /** 아직 시작하지 않은 작업에 이번 요청을 합친다(이유·시각은 최근 것으로). 그 사이 시작했으면 false. */
    default boolean joinQueued(String jobId, String triggerReason, LocalDateTime now) {
        return changeRequest(jobId, triggerReason, now, JobStatus.QUEUED) == 1;
    }

    /** 실행 중이던 작업을 모두 대기로 되돌린다. */
    default void requeueRunning() {
        changeStatus(JobStatus.RUNNING, JobStatus.QUEUED);
    }

    /** 진행률을 바꾼다. 작업이 지워졌으면(회원 탈퇴) false. */
    default boolean updateProgress(String jobId, int processedCount, int totalCount) {
        return changeProgress(jobId, processedCount, totalCount) == 1;
    }
}
