package com.example.benefit.domain.eligibility.entity;

import com.example.benefit.common.enums.MatchStatus;

import java.time.LocalDateTime;

/**
 * 판정 변경 이력 한 건(ELG-01). 이전 판정과 상태가 달라졌을 때만 남는다.
 *
 * @param reasonSentence 바뀐 상태를 만든 조건 문장. 모집 예정·신청 기간 종료·신청 가능성 높음처럼 상태 자체가 이유면 null
 * @param triggerReason  다시 판정한 계기(판정 작업의 trigger_reason, 상세 조회면 POLICY_VIEW)
 */
public record EligibilityChange(Long memberId, Long policyId, MatchStatus fromStatus, MatchStatus toStatus,
                                String reasonSentence, String triggerReason, LocalDateTime changedAt) {
}
