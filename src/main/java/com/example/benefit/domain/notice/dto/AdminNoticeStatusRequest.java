package com.example.benefit.domain.notice.dto;

import com.example.benefit.domain.notice.entity.NoticeStatus;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;

/**
 * API-135 공지 상태 변경 요청.
 *
 * @param scheduledAt 예약(SCHEDULED)으로 바꿀 때 필수이고 지금보다 뒤여야 한다(2037년까지)
 * @param version 조회할 때 받은 version
 */
public record AdminNoticeStatusRequest(
        @NotNull NoticeStatus status,
        OffsetDateTime scheduledAt,
        @NotNull Long version) {
}
