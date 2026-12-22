package com.example.benefit.notification.dto;

import com.example.benefit.common.enums.NewPolicyDigest;

import java.util.List;

/**
 * API-052·053 알림 설정. 웹 서비스 안의 알림(알림함)만 있어 받는 채널·야간 제한은 없다.
 */
public record NotificationSettings(
        DeadlineAlerts deadlineAlerts,
        boolean documentReminder,
        NewPolicyDigest newPolicyDigest,
        Categories categories,
        boolean notificationConsent
) {

    public record DeadlineAlerts(boolean enabled, List<Integer> offsets) {
    }

    /** 화면 알림 분류별 켜기·끄기. 끈 분류는 알림함에도 쌓이지 않는다. */
    public record Categories(boolean applicationSchedule, boolean extraDeadline, boolean newMatch,
                             boolean policyChanged, boolean inquiryAnswered) {
    }
}
