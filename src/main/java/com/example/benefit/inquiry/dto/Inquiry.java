package com.example.benefit.inquiry.dto;

import com.example.benefit.inquiry.InquiryCategory;
import com.example.benefit.inquiry.InquiryStatus;

import java.time.OffsetDateTime;

/**
 * 1:1 문의 (API-124 응답, API-125 목록 항목). 답변 전이면 answer·answeredAt은 null.
 */
public record Inquiry(
        Long inquiryId,
        InquiryCategory category,
        String categoryLabel,
        String title,
        String content,
        InquiryStatus status,
        String answer,
        OffsetDateTime answeredAt,
        OffsetDateTime createdAt
) {
}
