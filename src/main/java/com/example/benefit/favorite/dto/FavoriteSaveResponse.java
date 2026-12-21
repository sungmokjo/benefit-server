package com.example.benefit.favorite.dto;

import com.example.benefit.common.enums.NotificationType;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-049 관심 정책 저장 응답.
 * alertsSkippedReason: NOTIFICATION_CONSENT_OFF(알림 수신 미동의) / NO_SCHEDULE(상시·기간 정보 없음 — "공식 일정 확인 필요"), 해당 없으면 null.
 */
public record FavoriteSaveResponse(
        Long policyId,
        boolean favorite,
        List<ScheduledAlert> scheduledAlerts,
        String alertsSkippedReason
) {

    /** 예약된 기본 알림. offsetDays는 마감 D-n일 때만(APPLY_START면 생략). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ScheduledAlert(NotificationType type, Integer offsetDays, OffsetDateTime sendAt) {
    }
}
