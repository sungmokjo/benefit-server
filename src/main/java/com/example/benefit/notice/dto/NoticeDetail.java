package com.example.benefit.notice.dto;

import java.time.OffsetDateTime;

/**
 * API-121 공지사항 상세.
 */
public record NoticeDetail(
        Long noticeId,
        String title,
        String content,
        boolean pinned,
        OffsetDateTime publishedAt,
        OffsetDateTime updatedAt
) {
}
