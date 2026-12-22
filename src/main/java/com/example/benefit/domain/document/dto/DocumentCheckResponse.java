package com.example.benefit.domain.document.dto;

public record DocumentCheckResponse(Long policyId, Long documentId, boolean checked, Readiness readiness) {
}
