package com.example.benefit.domain.notice.dto;

import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-133 공지 등록 요청.
 *
 * @param title 임시 저장에도 필수
 * @param content 일반 텍스트(HTML은 해석하지 않는다). 게시·예약할 때 필수
 * @param link 선택
 * @param attachmentIds 올린 파일(API-138)의 fileId, 5개까지. 선택
 * @param pinned 상단 고정. 빼면 false
 * @param status DRAFT, SCHEDULED, PUBLISHED 중 하나
 * @param scheduledAt 예약(SCHEDULED)일 때 필수이고 지금보다 뒤여야 한다(2037년까지). 그 밖에는 무시한다
 */
public record AdminNoticeCreateRequest(
        @NotBlank @Size(max = 100) String title,
        @NotNull NoticeCategory category,
        @Size(max = 10_000) String content,
        @Valid AdminNoticeLink link,
        @Size(max = 5) List<@NotNull Long> attachmentIds,
        Boolean pinned,
        @NotNull NoticeStatus status,
        OffsetDateTime scheduledAt) implements AdminNoticeBody {
}
