package com.example.benefit.domain.comparison.repository;

import java.time.LocalDate;

/** 두 정책의 관계. policyAId < policyBId. */
public record PolicyRelation(Long id, Long policyAId, Long policyBId, RelationType relationType, RelationStatus relationStatus,
                             String message, String conditionText, String evidenceExcerpt, String evidenceUrl,
                             LocalDate evidenceDate) {
}
