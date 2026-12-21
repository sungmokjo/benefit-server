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
        boolean notificationConsent
) {

    public record Channels(boolean push, boolean email) {
    }

    public record QuietHours(boolean enabled, String start, String end) {
    }

    public record DeadlineAlerts(boolean enabled, List<Integer> offsets) {
    }
}
