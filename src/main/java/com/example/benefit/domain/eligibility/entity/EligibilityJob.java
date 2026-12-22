package com.example.benefit.domain.eligibility.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원 한 명의 전체 정책 판정 작업. 상태·진행률은 조건을 건 수정 쿼리로 바꾼다(EligibilityJobRepository). */
@Getter
@Entity
@Table(name = "eligibility_jobs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityJob {

    @Id
    private String jobId;

    private Long memberId;

    @Enumerated(EnumType.STRING)
    private JobStatus status;

    private String triggerReason;

    private int totalCount;

    private int processedCount;

    private LocalDateTime requestedAt;

    private LocalDateTime finishedAt;

    public static EligibilityJob queued(String jobId, Long memberId, String triggerReason, LocalDateTime requestedAt) {
        EligibilityJob job = new EligibilityJob();
        job.jobId = jobId;
        job.memberId = memberId;
        job.status = JobStatus.QUEUED;
        job.triggerReason = triggerReason;
        job.requestedAt = requestedAt;
        return job;
    }

    /** 진행률(%). 끝난 작업은 100. */
    public int progress() {
        if (status == JobStatus.DONE) {
            return 100;
        }
        return totalCount == 0 ? 0 : Math.min(100, processedCount * 100 / totalCount);
    }
}
