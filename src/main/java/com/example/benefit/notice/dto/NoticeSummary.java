package com.example.benefit.notice.dto;

import java.time.OffsetDateTime;

/**
 * API-120 공지사항 목록 항목.
 */
public record NoticeSummary(
        Long noticeId,
        String title,
        boolean pinned,
        OffsetDateTime publishedAt
) {
}
