package com.example.benefit.document.dto;

public record DocumentCheckResponse(Long policyId, Long documentId, boolean checked, Readiness readiness) {
}
