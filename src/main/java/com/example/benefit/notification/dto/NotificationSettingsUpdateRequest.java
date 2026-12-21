package com.example.benefit.notification.dto;

import com.example.benefit.common.enums.NewPolicyDigest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * API-053 알림 설정 변경 요청(통째로 저장). 모든 항목 필수.
 * deadlineAlerts.offsets는 7·3·1 중에서 고른다. quietHours 시각은 "HH:mm".
 */
public record NotificationSettingsUpdateRequest(
        @NotNull @Valid Channels channels,
        @NotNull @Valid QuietHours quietHours,
        @NotNull @Valid DeadlineAlerts deadlineAlerts,
        @NotNull Boolean documentReminder,
        @NotNull NewPolicyDigest newPolicyDigest,
        @NotNull @Valid Categories categories
) {

    /** 화면 알림 분류별 켜기·끄기. 5개 모두 필수. */
    public record Categories(@NotNull Boolean applicationSchedule, @NotNull Boolean extraDeadline,
                             @NotNull Boolean newMatch, @NotNull Boolean policyChanged,
                             @NotNull Boolean inquiryAnswered) {
    }

    /** 알림 채널. 이메일 알림은 쓰지 않아 앱 푸시만 있다. */
    public record Channels(@NotNull Boolean push) {
    }

    public record QuietHours(
            @NotNull Boolean enabled,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "HH:mm 형식으로 입력해 주세요") String start,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "HH:mm 형식으로 입력해 주세요") String end
    ) {
    }

    public record DeadlineAlerts(@NotNull Boolean enabled, @NotNull List<Integer> offsets) {
    }
}
