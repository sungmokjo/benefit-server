package com.example.benefit.domain.document.dto;

import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.util.List;

/**
 * API-044 서류 준비 현황(정책 통합). 공통 서류는 한 번만 보여준다.
 */
public record MyDocumentsResponse(List<Item> items, List<Warning> warnings, Readiness readiness) {

    /**
     * @param checked 이 서류가 필요한 모든 정책에서 체크됐으면 true
     */
    public record Item(Long documentId, String name, List<PolicyEntry> policies, boolean checked, String issuer,
                       String issueUrl) {
    }

    public record PolicyEntry(Long policyId, String name, DocumentRequirement requirement, Boolean myNeed,
                              boolean govCheck, String validityText, boolean checked) {
    }

    public record Warning(Long documentId, String message) {
    }
}
