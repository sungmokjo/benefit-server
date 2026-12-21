package com.example.benefit.domain.eligibility.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 정책 자격 규칙(ELG-01). 원문 발췌·출처와 함께 운영자 검수를 거친다. 이 서비스에서는 읽기만 한다.
 * profileField는 비교할 프로필 필드(API-018 필드명)이고, age는 birthYearMonth로 계산한 만 나이다.
 * unit이 MEDIAN_PERCENT면 기준중위소득 대비 비율(%) 기준이다.
 */
@Getter
@Entity
@Table(name = "eligibility_rules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityRule {

    @Id
    private Long id;

    private Long policyId;

    private int groupNo;

    @Enumerated(EnumType.STRING)
    private GroupLogic groupLogic;

    private int sortOrder;

    private String conditionName;

    @Enumerated(EnumType.STRING)
    private ConditionType conditionType;

    private String profileField;

    @Enumerated(EnumType.STRING)
    private RuleOperator ruleOperator;

    private String ruleValue;

    private String unit;

    private String criterionText;

    private String sourceExcerpt;

    private String sourceUrl;

    @Enumerated(EnumType.STRING)
    private RuleStatus ruleStatus;

    private int ruleVersion;

    private boolean recheckRequired;

    /** 승인된 규칙을 직접 만든다(판정 엔진 단위 테스트용). DB의 규칙은 운영 도구가 넣는다. */
    public EligibilityRule(Long id, Long policyId, int groupNo, GroupLogic groupLogic, int sortOrder, String conditionName,
                           ConditionType conditionType, String profileField, RuleOperator ruleOperator, String ruleValue,
                           String unit, String criterionText, String sourceExcerpt, String sourceUrl, int ruleVersion,
                           boolean recheckRequired) {
        this.id = id;
        this.policyId = policyId;
        this.groupNo = groupNo;
        this.groupLogic = groupLogic;
        this.sortOrder = sortOrder;
        this.conditionName = conditionName;
        this.conditionType = conditionType;
        this.profileField = profileField;
        this.ruleOperator = ruleOperator;
        this.ruleValue = ruleValue;
        this.unit = unit;
        this.criterionText = criterionText;
        this.sourceExcerpt = sourceExcerpt;
        this.sourceUrl = sourceUrl;
        this.ruleStatus = RuleStatus.APPROVED;
        this.ruleVersion = ruleVersion;
        this.recheckRequired = recheckRequired;
    }
}
