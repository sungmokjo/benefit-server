package com.example.benefit.domain.notice.dto;

import com.example.benefit.domain.notice.entity.NoticeCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * API-134 공지 수정 요청. 보낸 내용으로 통째로 바꾼다. 상태는 API-135로 바꾼다.
 *
 * @param content 일반 텍스트. 게시 중이거나 예약한 공지는 비울 수 없다
 * @param link 빼면 링크를 지운다
 * @param attachmentIds 5개까지. 빼면 첨부를 모두 뺀다
 * @param pinned 빼면 false
 * @param version 조회할 때 받은 version
 */
public record AdminNoticeUpdateRequest(
        @NotBlank @Size(max = 100) String title,
        @NotNull NoticeCategory category,
        @Size(max = 10_000) String content,
        @Valid AdminNoticeLink link,
        @Size(max = 5) List<@NotNull Long> attachmentIds,
        Boolean pinned,
        @NotNull Long version) implements AdminNoticeBody {
}
