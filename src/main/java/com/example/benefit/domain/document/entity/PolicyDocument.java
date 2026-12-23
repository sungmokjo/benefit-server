package com.example.benefit.domain.document.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 정책별 서류. 원문 문구를 서류 마스터에 연결하고 필수·선택·조건부를 정한다.
 * 수집한 원문에서 자동으로 나눈 것(PolicyDocumentFiller)이거나, 운영자가 고쳐 저장한 것(API-088)이다.
 */
@Getter
@Entity
@Table(name = "policy_documents")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long policyId;
    private Long documentId;
    @Enumerated(EnumType.STRING)
    private DocumentRequirement requirement;
    private String conditionText;
    private String conditionField;
    @Enumerated(EnumType.STRING)
    private ConditionOperator conditionOperator;
    /** 조건 값(JSON) */
    private String conditionValue;
    /** 정부24 '공무원확인구비서류' — 행정정보 공동이용에 동의하면 담당 공무원이 확인 */
    private boolean govCheck;
    /** 원문 서류 문구가 모호해 '기관 확인 필요'를 붙여야 하면 true */
    private boolean needsAgencyCheck;
    /** 원문에 있는 발급 유효기간만. 없으면 null(추정 금지) */
    private String validityText;
    private String sourceText;
    private int sortOrder;

    public static PolicyDocument create(Long policyId, Long documentId, DocumentRequirement requirement,
                                        String conditionText, String conditionField,
                                        ConditionOperator conditionOperator, String conditionValue,
                                        boolean govCheck, boolean needsAgencyCheck, String validityText,
                                        String sourceText, int sortOrder) {
        PolicyDocument document = new PolicyDocument();
        document.policyId = policyId;
        document.documentId = documentId;
        document.requirement = requirement;
        document.conditionText = conditionText;
        document.conditionField = conditionField;
        document.conditionOperator = conditionOperator;
        document.conditionValue = conditionValue;
        document.govCheck = govCheck;
        document.needsAgencyCheck = needsAgencyCheck;
        document.validityText = validityText;
        document.sourceText = sourceText;
        document.sortOrder = sortOrder;
        return document;
    }
}
