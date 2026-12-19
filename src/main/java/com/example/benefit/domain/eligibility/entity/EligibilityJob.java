package com.example.benefit.domain.eligibility.entity;

import java.time.LocalDateTime;

/** 회원 한 명의 전체 정책 판정 작업. */
public record EligibilityJob(String jobId, Long memberId, JobStatus status, String triggerReason,
                             int totalCount, int processedCount, LocalDateTime requestedAt, LocalDateTime finishedAt) {

    /** 진행률(%). 끝난 작업은 100. */
    public int progress() {
        if (status == JobStatus.DONE) {
            return 100;
        }
        return totalCount == 0 ? 0 : Math.min(100, processedCount * 100 / totalCount);
    }
}
