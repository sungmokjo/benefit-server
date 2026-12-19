package com.example.benefit.domain.aiexplanation.repository;

/** 검수된 용어 풀이. policyId가 있으면 그 정책 전용 풀이. */
public record GlossaryTerm(Long id, String term, String definition, String sourceName, String sourceUrl, Long policyId) {
}
