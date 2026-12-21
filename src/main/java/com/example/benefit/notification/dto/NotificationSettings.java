package com.example.benefit.notification.dto;

import com.example.benefit.common.enums.NewPolicyDigest;

import java.util.List;

/**
 * API-052·053 알림 설정. 시각은 "HH:mm".
 */
public record NotificationSettings(
        Channels channels,
        QuietHours quietHours,
        DeadlineAlerts deadlineAlerts,
        boolean documentReminder,
        NewPolicyDigest newPolicyDigest,
        Categories categories,
        boolean notificationConsent
) {

    /** 화면 알림 분류별 켜기·끄기. 끈 분류는 알림함에도 쌓이지 않는다. */
    public record Categories(boolean applicationSchedule, boolean extraDeadline, boolean newMatch,
                             boolean policyChanged, boolean inquiryAnswered) {
    }

    /** 알림 채널. 이메일 알림은 쓰지 않아 앱 푸시만 있다. */
    public record Channels(boolean push) {
    }

    public record QuietHours(boolean enabled, String start, String end) {
    }

    public record DeadlineAlerts(boolean enabled, List<Integer> offsets) {
    }
}
