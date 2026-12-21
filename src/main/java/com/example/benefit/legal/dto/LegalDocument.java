package com.example.benefit.legal.dto;

import com.example.benefit.legal.LegalDocumentType;

import java.time.LocalDate;

/**
 * API-126 약관·정책 문서. current는 현재 시행 중인 버전이면 true.
 */
public record LegalDocument(
        LegalDocumentType type,
        String version,
        String title,
        String content,
        LocalDate effectiveFrom,
        boolean current
) {
}
