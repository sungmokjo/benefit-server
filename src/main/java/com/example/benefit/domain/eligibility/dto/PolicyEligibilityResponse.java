package com.example.benefit.domain.eligibility.dto;

import com.example.benefit.common.enums.MatchStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-029 정책별 조건 판정·근거 (ELG-01·02).
 *
 * @param missingFields       회원이 답하면 판정이 달라질 수 있는 프로필 필드(지금 물을 수 있는 보완 질문 대상). 최근 30일 안에
 *                            답한 항목은 '모름'이었어도 다시 묻지 않으므로 넣지 않는다
 * @param ruleVersion         판정에 쓴 규칙 버전. 검수된 규칙이 없으면 null
 * @param ruleRecheck         원문이 바뀌어 규칙 재검수 전이면 true("정책 내용이 바뀌어 재확인 중" 배지)
 * @param policyDataUpdatedAt 정책 데이터 수정일
 */
public record PolicyEligibilityResponse(Long policyId, MatchStatus status, String statusLabel,
                                        List<EligibilityReason> reasons, List<String> missingFields,
                                        Integer ruleVersion, boolean ruleRecheck, OffsetDateTime judgedAt,
                                        LocalDate policyDataUpdatedAt, String disclaimer) {

    public static final String DISCLAIMER = "최종 지원 여부는 담당 기관 심사로 결정됩니다";
}
