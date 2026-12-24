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
 * @param job               판정 작업. 상황 입력을 마치지 않았거나 처리 정지 중이라 판정하지 않았으면 null
 * @param counts            조건을 맞춰 본 정책의 MatchStatus별 수(0도 포함). 모두 더하면 화면의 "정책 N개를 확인했어요"가 된다.
 *                          검수된 조건이 없어 맞춰 보지 못한 정책(NOT_JUDGED)은 넣지 않는다
 * @param deadlineSoon      마감 7일 이내 정책 수(대상 아님·신청 기간 종료 제외)
 * @param followUpQuestions 지금 답할 수 있는 보완 질문 수(ONB-04). 보완 질문 목록(API-020)에서 같은 질문(questionId)을 한 번만 센 수
 * @param judgedAt          마지막 판정 시각. 판정 결과가 없으면 null
 * @param staleSources      수집이 밀린 원천. 있으면 "일부 기관 정보가 최신이 아닐 수 있어요" 배너
 * @param processingSuspended 회원이 요청한 개인정보 처리 정지 중이라 판정하지 않으면 true(PRF-02). 회원이 다시 켜면 false
 */
public record EligibilitySummaryResponse(Job job, Map<MatchStatus, Integer> counts, int deadlineSoon,
                                         int followUpQuestions, OffsetDateTime judgedAt,
                                         List<StaleSource> staleSources, String disclaimer,
                                         boolean processingSuspended) {

    public record Job(String jobId, JobStatus status, int progress) {

        public static Job of(EligibilityJob job) {
            return new Job(job.getJobId(), job.getStatus(), job.progress());
        }
    }

    public record StaleSource(String source, OffsetDateTime lastSuccessAt) {
    }
}
