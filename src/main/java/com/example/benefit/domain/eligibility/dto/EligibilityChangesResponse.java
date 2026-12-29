package com.example.benefit.domain.eligibility.dto;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.ChangeDirection;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 판정 변경 이력 (ELG-01, 마이페이지 '최근 판정이 바뀐 정책'). 최근 순.
 */
public record EligibilityChangesResponse(List<Item> items) {

    /**
     * @param direction 새로 맞음 / 더 이상 맞지 않음 / 그 밖의 변화
     * @param reason    바뀐 상태를 만든 조건 문장(예: "[미충족] 나이: 만 30세 — 기준 '만 25세 이하'").
     *                  모집 예정·신청 기간 종료·신청 가능성 높음처럼 상태 자체가 이유면 null
     * @param trigger   다시 판정한 계기(PROFILE_UPDATED, DAILY_REFRESH, RULES_UPDATED, SENSITIVE_CONSENT_WITHDRAWN, TRACKED_POLICY_CHANGED,
     *                  POLICY_VIEW 등)
     */
    public record Item(Long policyId, String policyName, String organization, ChangeDirection direction,
                       MatchStatus fromStatus, String fromStatusLabel, MatchStatus toStatus, String toStatusLabel,
                       String reason, String trigger, OffsetDateTime changedAt) {
    }
}
