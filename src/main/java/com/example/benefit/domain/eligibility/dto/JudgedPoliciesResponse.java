package com.example.benefit.domain.eligibility.dto;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.RuleResult;

import java.util.List;

/**
 * 판정한 정책 목록 — 맞춤 혜택 화면의 카드별 조건 표시와 '조건이 맞지 않는 정책' 목록용
 * (ELG-01·02, 노션 API 목록에 번호 없음). 판정 상태 순서(신청 가능성 높음 → … → 해당하지 않음), 같은 상태 안에서는 정책 이름 순.
 */
public record JudgedPoliciesResponse(List<Item> items) {

    /**
     * @param conditions 조건별 결과(신청 기간 제외). 카드의 '충족 / 확인 필요' 표시용
     * @param reason     해당하지 않음·일부 조건 미충족이면 맞지 않는 조건과 내 입력(예: "만 25세 이하 (입력: 만 30세)").
     *                   그 밖의 상태면 null
     */
    public record Item(Long policyId, String policyName, String organization, MatchStatus status, String statusLabel,
                       List<Condition> conditions, String reason) {
    }

    /**
     * @param name      조건 이름(예: "나이")
     * @param criterion 기준 문구(예: "만 19~39세")
     * @param result    PASS 충족 / FAIL 미충족 / UNKNOWN 확인 필요
     */
    public record Condition(String name, String criterion, RuleResult result) {
    }
}
