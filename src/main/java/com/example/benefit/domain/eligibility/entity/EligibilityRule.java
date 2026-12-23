package com.example.benefit.domain.eligibility.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 정책 자격 규칙(ELG-01). 원문 발췌·출처와 함께 검수를 거친다. 규칙은 저장소의 규칙 파일(resources/rules)에 쓰고 PR로 검수하며,
 * 서버가 시작할 때와 수집이 끝난 뒤 이 표에 맞춰 넣는다(ADM-01, RuleSyncService).
 * profileField는 비교할 프로필 필드(API-018 필드명)이고, age는 birthYearMonth로 계산한 만 나이다.
 * unit이 MEDIAN_PERCENT(또는 MEDIAN_PERCENT_연도)면 기준중위소득 대비 비율(%) 기준이다.
 */
@Getter
@Entity
@Table(name = "eligibility_rules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityRule {

    /** 비교할 수 없는 조건(UNSTRUCTURED)의 profileField. 소득에 대한 조건이면 소득 항목을 그대로 둔다. */
    public static final String NO_FIELD = "unstructured";
    /** 규칙 파일에서 온 규칙의 reviewedBy. 이 값이 있는 규칙만 파일이 없어질 때 함께 내린다. */
    public static final String RULE_FILE = "RULE_FILE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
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

    private String reviewedBy;

    private LocalDateTime approvedAt;

    /** 규칙 파일의 규칙(PR 검수를 마쳤으므로 바로 승인 상태다). */
    public static EligibilityRule fromFile(Long policyId, int groupNo, GroupLogic groupLogic, int sortOrder,
                                           String conditionName, ConditionType conditionType, String profileField,
                                           RuleOperator ruleOperator, String ruleValue, String unit, String excerpt,
                                           String sourceUrl, int ruleVersion, boolean recheckRequired, LocalDateTime appliedAt) {
        EligibilityRule rule = new EligibilityRule(null, policyId, groupNo, groupLogic, sortOrder, conditionName, conditionType,
                profileField, ruleOperator, ruleValue, unit, excerpt, excerpt, sourceUrl, ruleVersion, recheckRequired);
        rule.reviewedBy = RULE_FILE;
        rule.approvedAt = appliedAt;
        return rule;
    }

    /** 더 이상 판정에 쓰지 않는다. 기록으로만 남긴다. */
    public void retire() {
        this.ruleStatus = RuleStatus.RETIRED;
    }

    public void markRecheck(boolean recheckRequired) {
        this.recheckRequired = recheckRequired;
    }

    /** 승인된 규칙을 직접 만든다(판정 엔진 단위 테스트용). DB의 규칙은 규칙 파일에서 온다. */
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
