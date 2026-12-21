package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.domain.aiexplanation.dto.GlossaryResponse;
import com.example.benefit.domain.aiexplanation.entity.GlossaryTerm;
import com.example.benefit.domain.aiexplanation.repository.GlossaryTermRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 원문 속 어려운 용어 풀이(AI-02, API-039). 풀이는 AI가 만들지 않고 검수된 사전에서만 가져온다.
 * 정책 전용 풀이가 있으면 공통 풀이보다 우선하고, 긴 용어부터 겹치지 않게 위치를 잡는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GlossaryService {

    private final PolicyRepository policyRepository;
    private final GlossaryTermRepository glossaryTermRepository;

    public GlossaryResponse glossary(Long policyId) {
        Map<String, String> fields = policyRepository.getById(policyId).sourceTexts();
        List<GlossaryTerm> terms = effectiveTerms(glossaryTermRepository.findReviewedFor(policyId));

        List<GlossaryResponse.Term> located = new ArrayList<>();
        fields.forEach((field, text) -> located.addAll(locate(field, text, terms)));
        return new GlossaryResponse(located);
    }

    /** 같은 용어가 공통·정책 전용 둘 다 있으면 정책 전용만 남기고, 긴 용어부터 정렬한다. */
    private static List<GlossaryTerm> effectiveTerms(List<GlossaryTerm> reviewed) {
        Map<String, GlossaryTerm> byTerm = new LinkedHashMap<>();
        for (GlossaryTerm term : reviewed) {
            if (term.getTerm() == null || term.getTerm().isBlank()) {
                continue;
            }
            byTerm.merge(term.getTerm(), term, (existing, candidate) -> candidate.getPolicyId() != null ? candidate : existing);
        }
        return byTerm.values().stream()
                .sorted(Comparator.comparingInt((GlossaryTerm term) -> term.getTerm().length()).reversed())
                .toList();
    }

    private static List<GlossaryResponse.Term> locate(String field, String text, List<GlossaryTerm> terms) {
        boolean[] taken = new boolean[text.length()];
        List<GlossaryResponse.Term> found = new ArrayList<>();
        for (GlossaryTerm term : terms) {
            int from = 0;
            int start;
            while ((start = text.indexOf(term.getTerm(), from)) >= 0) {
                int end = start + term.getTerm().length();
                if (isFree(taken, start, end)) {
                    for (int i = start; i < end; i++) {
                        taken[i] = true;
                    }
                    found.add(new GlossaryResponse.Term(term.getTerm(), field, start, end, term.getDefinition(),
                            term.getSourceName(), term.getSourceUrl(), term.getPolicyId() != null));
                }
                from = end;
            }
        }
        found.sort(Comparator.comparingInt(GlossaryResponse.Term::start));
        return found;
    }

    private static boolean isFree(boolean[] taken, int start, int end) {
        for (int i = start; i < end; i++) {
            if (taken[i]) {
                return false;
            }
        }
        return true;
    }
}
