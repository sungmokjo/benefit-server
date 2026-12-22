package com.example.benefit.domain.comparison.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 두 정책의 중복 수혜 관계(운영자 검수본). policyAId < policyBId. 이 서비스에서는 읽기만 한다. */
@Getter
@Entity
@Table(name = "policy_relations")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyRelation {

    @Id
    private Long id;

    // 기본 이름 규칙으로는 policy_aid가 되어 컬럼 이름을 직접 적는다
    @Column(name = "policy_a_id")
    private Long policyAId;

    @Column(name = "policy_b_id")
    private Long policyBId;

    @Enumerated(EnumType.STRING)
    private RelationType relationType;

    @Enumerated(EnumType.STRING)
    private RelationStatus relationStatus;

    private String message;

    private String conditionText;

    private String evidenceExcerpt;

    private String evidenceUrl;

    private LocalDate evidenceDate;
}
