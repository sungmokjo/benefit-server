package com.example.benefit.domain.notice.dto;

import com.example.benefit.domain.notice.entity.AdminNotice;
import com.example.benefit.domain.notice.entity.NoticeStatus;

/**
 * API-133~136 저장한 공지.
 *
 * @param version 다음 수정 요청에 보낼 값
 */
public record AdminNoticeSaveResponse(Long noticeId, NoticeStatus status, long version) {

    public static AdminNoticeSaveResponse from(AdminNotice notice) {
        return new AdminNoticeSaveResponse(notice.getId(), notice.getStatus(), notice.getVersion());
    }
}
