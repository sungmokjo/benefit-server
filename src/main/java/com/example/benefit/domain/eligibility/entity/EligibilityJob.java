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

/** 회원 한 명의 전체 정책 판정 작업. 시작한 뒤의 진행률·끝은 수정 쿼리로 바꾼다(EligibilityJobRepository). */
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

    /** 판정을 시작할 때 본, 입력(상황 입력 답·민감정보 동의)이 마지막으로 바뀐 시각. 시작 전이거나 입력이 없으면 null */
    private LocalDateTime inputChangedAt;

    public static EligibilityJob queued(String jobId, Long memberId, String triggerReason, LocalDateTime requestedAt) {
        EligibilityJob job = new EligibilityJob();
        job.jobId = jobId;
        job.memberId = memberId;
        job.status = JobStatus.QUEUED;
        job.triggerReason = triggerReason;
        job.requestedAt = requestedAt;
        return job;
    }

    /** 판정을 시작한다. */
    public void run(LocalDateTime inputChangedAt) {
        this.status = JobStatus.RUNNING;
        this.inputChangedAt = inputChangedAt;
    }

    /** 판정을 시작한 뒤에 입력이 바뀌었는지. 아직 시작하지 않은 작업은 시작할 때 읽으므로 false. */
    public boolean isOutdated(LocalDateTime changedAt) {
        return status != JobStatus.QUEUED && changedAt != null
                && (inputChangedAt == null || changedAt.isAfter(inputChangedAt));
    }

    /** 진행률(%). 끝난 작업은 100. */
    public int progress() {
        if (status == JobStatus.DONE) {
            return 100;
        }
        return totalCount == 0 ? 0 : Math.min(100, processedCount * 100 / totalCount);
    }
}
