package com.example.benefit.inquiry.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * API-124 1:1 문의 등록 요청.
 * category: ACCOUNT / BENEFIT / JUDGMENT / APPLICATION / BUG / ETC
 */
public record InquiryCreateRequest(
        @NotBlank String category,
        @NotBlank @Size(max = 100) String title,
        @NotBlank @Size(max = 2000) String content
) {
}
