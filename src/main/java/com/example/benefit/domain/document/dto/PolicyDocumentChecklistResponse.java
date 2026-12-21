package com.example.benefit.domain.document.dto;

import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.util.List;

/**
 * API-042 필요 서류 체크리스트. 비로그인이면 myNeed·checked·readiness가 null.
 */
public record PolicyDocumentChecklistResponse(Long policyId, List<Item> items, Readiness readiness) {

    /**
     * @param notice 원문 서류 문구가 모호하면 "기관 확인 필요"
     */
    public record Item(
            Long documentId,
            String name,
            DocumentRequirement requirement,
            String conditionText,
            Boolean myNeed,
            boolean govCheck,
            String issuer,
            String issueUrl,
            String validityText,
            String sourceText,
            Boolean checked,
            String notice
    ) {
    }
}
