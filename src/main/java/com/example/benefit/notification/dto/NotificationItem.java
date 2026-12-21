package com.example.benefit.notification.dto;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.notification.NotificationDelivery;

import java.time.OffsetDateTime;

/**
 * API-054 알림함 항목. policyId는 묶음 알림이면 null, readAt은 안 읽었으면 null.
 */
public record NotificationItem(
        Long notificationId,
        NotificationType type,
        String title,
        String body,
        Long policyId,
        OffsetDateTime createdAt,
        OffsetDateTime readAt,
        NotificationDelivery delivery
) {
}
