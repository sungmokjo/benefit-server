package com.example.benefit.domain.eligibility.dto;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * API-028 판정 요약·진행 상태 (ELG-01·02, BEN-01).
 *
 * @param checkedPolicies   판정한 정책 수(해당하지 않음 포함, 검수된 조건이 없어 판정하지 않은 정책 제외) — "정책 N개를 확인했어요"
 * @param counts            MatchStatus별 정책 수(0도 포함). 해당하지 않음(NOT_ELIGIBLE)은 맨 뒤
 * @param deadlineSoon      마감 7일 이내 정책 수
 * @param followUpQuestions 보완 질문 수(ONB-04) — '추가 정보 확인 필요'를 만든 프로필 필드 수
 * @param judgedAt          마지막 판정 시각. 판정 결과가 없으면 null
 * @param staleSources      수집이 밀린 원천. 있으면 "일부 기관 정보가 최신이 아닐 수 있어요" 배너
 */
public record EligibilitySummaryResponse(Job job, int checkedPolicies, Map<MatchStatus, Integer> counts, int deadlineSoon,
                                         int followUpQuestions, OffsetDateTime judgedAt,
                                         List<StaleSource> staleSources, String disclaimer) {

    public record Job(String jobId, JobStatus status, int progress) {

        public static Job of(EligibilityJob job) {
            return new Job(job.getJobId(), job.getStatus(), job.progress());
        }
    }

    public record StaleSource(String source, OffsetDateTime lastSuccessAt) {
    }
}
