package com.example.benefit.domain.eligibility.entity;

/**
 * 정책 자격 규칙(ELG-01). 원문 발췌·출처와 함께 운영자 검수를 거친다.
 *
 * @param profileField 비교할 프로필 필드(API-018 필드명). age는 birthYearMonth로 계산한 만 나이
 * @param unit         단위. MEDIAN_PERCENT면 기준중위소득 대비 비율(%) 기준
 */
public record EligibilityRule(Long id, Long policyId, int groupNo, GroupLogic groupLogic, int sortOrder,
                              String conditionName, ConditionType conditionType, String profileField,
                              RuleOperator ruleOperator, String ruleValue, String unit, String criterionText,
                              String sourceExcerpt, String sourceUrl, int ruleVersion, boolean recheckRequired) {
}
