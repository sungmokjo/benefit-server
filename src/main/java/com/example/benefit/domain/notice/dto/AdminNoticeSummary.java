package com.example.benefit.domain.notice.dto;

import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.notice.entity.AdminNotice;
import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import java.time.OffsetDateTime;

/**
 * API-131 공지 목록 항목.
 *
 * @param publishedAt 게시한 시각. 게시한 적이 없으면 null
 * @param scheduledAt 예약 시각. 예약(SCHEDULED)이 아니면 null
 * @param createdByName 등록한 운영자 이름
 */
public record AdminNoticeSummary(
        Long noticeId,
        String title,
        NoticeCategory category,
        NoticeStatus status,
        boolean pinned,
        OffsetDateTime publishedAt,
        OffsetDateTime scheduledAt,
        String createdByName,
        OffsetDateTime updatedAt) {

    public static AdminNoticeSummary from(AdminNotice notice) {
        return new AdminNoticeSummary(notice.getId(), notice.getTitle(), notice.getCategory(), notice.getStatus(),
                notice.isPinned(), KstTime.of(notice.shownPublishedAt()), KstTime.of(notice.getScheduledAt()),
                notice.getCreatedByName(), KstTime.of(notice.getUpdatedAt()));
    }
}
