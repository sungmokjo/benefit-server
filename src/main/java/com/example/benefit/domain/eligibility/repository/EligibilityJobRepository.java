package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface EligibilityJobRepository extends Repository<EligibilityJob, String> {

    /** 아직 끝나지 않은 작업 상태. */
    List<JobStatus> ACTIVE_STATUSES = List.of(JobStatus.QUEUED, JobStatus.RUNNING);

    EligibilityJob save(EligibilityJob job);

    Optional<EligibilityJob> findById(String jobId);

    Optional<EligibilityJob> findFirstByMemberIdAndStatusInOrderByRequestedAtDesc(Long memberId,
                                                                                Collection<JobStatus> statuses);

    @Query("""
            SELECT j FROM EligibilityJob j
             WHERE j.memberId = :memberId
             ORDER BY CASE WHEN j.status IN :active THEN 0 ELSE 1 END, j.requestedAt DESC
            """)
    List<EligibilityJob> findActiveFirst(@Param("memberId") Long memberId, @Param("active") Collection<JobStatus> active,
                                         Pageable pageable);

    /** 대기 중인 작업만 실행 중으로 바꾼다. 바뀐 행 수(0이면 다른 실행이 먼저 가져감). */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE EligibilityJob j SET j.status = :running, j.totalCount = :total
             WHERE j.jobId = :jobId AND j.status = :queued
            """)
    int changeStatus(@Param("jobId") String jobId, @Param("total") int totalCount, @Param("queued") JobStatus queued,
                     @Param("running") JobStatus running);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE EligibilityJob j SET j.processedCount = :processed WHERE j.jobId = :jobId")
    void updateProgress(@Param("jobId") String jobId, @Param("processed") int processedCount);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE EligibilityJob j SET j.status = :status, j.processedCount = :processed, j.finishedAt = :finishedAt
             WHERE j.jobId = :jobId
            """)
    void finish(@Param("jobId") String jobId, @Param("status") JobStatus status, @Param("processed") int processedCount,
                @Param("finishedAt") LocalDateTime finishedAt);

    /** 최근 작업. 진행 중인 작업이 있으면 그것. */
    default Optional<EligibilityJob> findLatest(Long memberId) {
        return findActiveFirst(memberId, ACTIVE_STATUSES, PageRequest.of(0, 1)).stream().findFirst();
    }

    default Optional<EligibilityJob> findActive(Long memberId) {
        return findFirstByMemberIdAndStatusInOrderByRequestedAtDesc(memberId, ACTIVE_STATUSES);
    }

    /** 대기 중인 작업을 실행 중으로 바꾼다. 다른 실행이 먼저 가져갔으면 false. */
    default boolean markRunning(String jobId, int totalCount) {
        return changeStatus(jobId, totalCount, JobStatus.QUEUED, JobStatus.RUNNING) == 1;
    }
}
