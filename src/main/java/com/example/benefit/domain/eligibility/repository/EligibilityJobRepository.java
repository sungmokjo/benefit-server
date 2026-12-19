package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class EligibilityJobRepository {

    private static final String COLUMNS = """
            SELECT job_id, member_id, status, trigger_reason, total_count, processed_count, requested_at, finished_at
            FROM eligibility_jobs
            """;

    private final JdbcClient jdbcClient;

    public void insert(EligibilityJob job) {
        jdbcClient.sql("""
                        INSERT INTO eligibility_jobs (job_id, member_id, status, trigger_reason, requested_at)
                        VALUES (:jobId, :memberId, :status, :triggerReason, :requestedAt)
                        """)
                .param("jobId", job.jobId())
                .param("memberId", job.memberId())
                .param("status", job.status().name())
                .param("triggerReason", job.triggerReason())
                .param("requestedAt", job.requestedAt())
                .update();
    }

    public Optional<EligibilityJob> find(String jobId) {
        return jdbcClient.sql(COLUMNS + " WHERE job_id = :jobId")
                .param("jobId", jobId)
                .query(EligibilityJob.class)
                .optional();
    }

    /** 최근 작업. 진행 중인 작업이 있으면 그것. */
    public Optional<EligibilityJob> findLatest(Long memberId) {
        return jdbcClient.sql(COLUMNS + """
                         WHERE member_id = :memberId
                        ORDER BY CASE WHEN status IN ('QUEUED', 'RUNNING') THEN 0 ELSE 1 END, requested_at DESC
                        LIMIT 1
                        """)
                .param("memberId", memberId)
                .query(EligibilityJob.class)
                .optional();
    }

    public Optional<EligibilityJob> findActive(Long memberId) {
        return jdbcClient.sql(COLUMNS + """
                         WHERE member_id = :memberId AND status IN ('QUEUED', 'RUNNING')
                        ORDER BY requested_at DESC
                        LIMIT 1
                        """)
                .param("memberId", memberId)
                .query(EligibilityJob.class)
                .optional();
    }

    /** 대기 중인 작업을 실행 중으로 바꾼다. 다른 실행이 먼저 가져갔으면 false. */
    public boolean markRunning(String jobId, int totalCount) {
        return jdbcClient.sql("""
                        UPDATE eligibility_jobs SET status = 'RUNNING', total_count = :total
                        WHERE job_id = :jobId AND status = 'QUEUED'
                        """)
                .param("total", totalCount)
                .param("jobId", jobId)
                .update() == 1;
    }

    public void updateProgress(String jobId, int processedCount) {
        jdbcClient.sql("UPDATE eligibility_jobs SET processed_count = :processed WHERE job_id = :jobId")
                .param("processed", processedCount)
                .param("jobId", jobId)
                .update();
    }

    public void finish(String jobId, JobStatus status, int processedCount, LocalDateTime finishedAt) {
        jdbcClient.sql("""
                        UPDATE eligibility_jobs SET status = :status, processed_count = :processed, finished_at = :finishedAt
                        WHERE job_id = :jobId
                        """)
                .param("status", status.name())
                .param("processed", processedCount)
                .param("finishedAt", finishedAt)
                .param("jobId", jobId)
                .update();
    }
}
