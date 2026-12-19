package com.example.benefit.domain.aiexplanation.dto;

import java.util.List;

/** API-039 원문 속 어려운 용어의 위치와 검수된 풀이. end는 포함하지 않는다. */
public record GlossaryResponse(List<Term> terms) {

    public record Term(String term, String field, int start, int end, String definition, String sourceName,
                       String sourceUrl, boolean policySpecific) {
    }
}
