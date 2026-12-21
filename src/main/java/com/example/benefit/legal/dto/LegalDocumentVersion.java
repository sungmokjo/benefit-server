package com.example.benefit.legal.dto;

import java.time.LocalDate;

/**
 * API-127 문서 버전 목록 항목. upcoming은 시행일이 아직 오지 않은(개정 예고) 버전.
 */
public record LegalDocumentVersion(
        String version,
        String title,
        LocalDate effectiveFrom,
        boolean current,
        boolean upcoming
) {
}
