package com.example.benefit.legal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * 운영자: 약관·정책 문서 새 버전 등록 요청.
 * type: TERMS / PRIVACY_POLICY / PRIVACY_REQUIRED / SENSITIVE / NOTIFICATION / DOCUMENT_UPLOAD
 * effectiveFrom이 되면 자동으로 현재 버전이 된다(오늘이면 바로). 과거 날짜는 받지 않는다.
 */
public record LegalDocumentCreateRequest(
        @NotBlank String type,
        @NotBlank @Size(max = 20) String version,
        @NotBlank @Size(max = 100) String title,
        @NotBlank String content,
        @NotNull LocalDate effectiveFrom
) {
}
