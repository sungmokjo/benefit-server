package com.example.benefit.domain.notice.dto;

import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.contentfile.dto.ContentFileInfo;
import com.example.benefit.domain.notice.entity.AdminNotice;
import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-132 공지 상세.
 *
 * @param publishedAt 게시한 시각. 게시한 적이 없으면 null
 * @param scheduledAt 예약 시각. 예약(SCHEDULED)이 아니면 null
 * @param createdByName 등록한 운영자 이름
 * @param content 아직 본문을 안 쓴 임시 저장이면 null
 * @param link 링크가 없으면 null
 * @param version 수정·상태 변경·고정 요청에 보낼 값
 */
public record AdminNoticeDetail(
        Long noticeId,
        String title,
        NoticeCategory category,
        NoticeStatus status,
        boolean pinned,
        OffsetDateTime publishedAt,
        OffsetDateTime scheduledAt,
        String createdByName,
        OffsetDateTime updatedAt,
        String content,
        AdminNoticeLink link,
        List<ContentFileInfo> attachments,
        long version) {

    public static AdminNoticeDetail of(AdminNotice notice, List<ContentFileInfo> attachments) {
        return new AdminNoticeDetail(notice.getId(), notice.getTitle(), notice.getCategory(), notice.getStatus(),
                notice.isPinned(), KstTime.of(notice.shownPublishedAt()), KstTime.of(notice.getScheduledAt()),
                notice.getCreatedByName(), KstTime.of(notice.getUpdatedAt()),
                notice.getContent().isEmpty() ? null : notice.getContent(),
                notice.getLinkUrl() == null ? null : new AdminNoticeLink(notice.getLinkLabel(), notice.getLinkUrl()),
                attachments, notice.getVersion());
    }
}
