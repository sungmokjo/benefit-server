package com.example.benefit.domain.aiexplanation.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 용어 풀이. policyId가 있으면 그 정책 전용 풀이. 검수(reviewed)를 마친 것만 보여준다. */
@Getter
@Entity
@Table(name = "glossary_terms")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GlossaryTerm {

    @Id
    private Long id;

    private String term;

    private String definition;

    private String sourceName;

    private String sourceUrl;

    private Long policyId;

    private boolean reviewed;
}
