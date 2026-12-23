package com.example.benefit.inquiry.dto;

import com.example.benefit.inquiry.InquiryCategory;
import com.example.benefit.inquiry.InquiryStatus;

import java.time.OffsetDateTime;

/**
 * 1:1 문의 (API-124 응답, API-125 목록 항목). 답변 전이면 answer·answeredAt은 null.
 * replyEmail: 답변을 받을 메일 주소, 입력하지 않았으면 null.
 */
public record Inquiry(
        Long inquiryId,
        InquiryCategory category,
        String categoryLabel,
        String title,
        String content,
        String replyEmail,
        InquiryStatus status,
        String answer,
        OffsetDateTime answeredAt,
        OffsetDateTime createdAt
) {
}
