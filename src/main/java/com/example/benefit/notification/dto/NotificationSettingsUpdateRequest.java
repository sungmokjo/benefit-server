package com.example.benefit.notification.dto;

import com.example.benefit.common.enums.NewPolicyDigest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * API-053 알림 설정 변경 요청(통째로 저장). 모든 항목 필수.
 * deadlineAlerts.offsets는 7·3·1 중에서 고른다.
 */
public record NotificationSettingsUpdateRequest(
        @NotNull @Valid DeadlineAlerts deadlineAlerts,
        @NotNull Boolean documentReminder,
        @NotNull NewPolicyDigest newPolicyDigest,
        @NotNull @Valid Categories categories
) {

    public record DeadlineAlerts(@NotNull Boolean enabled, @NotNull List<Integer> offsets) {
    }

    /** 화면 알림 분류별 켜기·끄기. 5개 모두 필수. */
    public record Categories(@NotNull Boolean applicationSchedule, @NotNull Boolean extraDeadline,
                             @NotNull Boolean newMatch, @NotNull Boolean policyChanged,
                             @NotNull Boolean inquiryAnswered) {
    }
}
