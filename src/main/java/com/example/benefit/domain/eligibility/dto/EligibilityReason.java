package com.example.benefit.domain.eligibility.dto;

import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.RuleResult;

/**
 * 조건별 판정 근거(명세 6장 Reason). 값이 없는 필드도 빼지 않고 null로 준다.
 *
 * @param unknownReason  result가 UNKNOWN일 때만
 * @param myValueSummary 내 값 요약(정확한 금액 대신 표시용 요약)
 * @param sentence       [충족] / [미충족] / [확인 필요] 템플릿 문장
 */
public record EligibilityReason(String conditionName, ConditionType conditionType, RuleResult result,
                                UnknownReason unknownReason, String myValueSummary, String criterionText,
                                String sentence, String sourceExcerpt, String sourceUrl) {
}
