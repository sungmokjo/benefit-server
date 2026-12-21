package com.example.benefit.notification.dto;

import java.util.List;

/**
 * API-054 알림함 응답 본문.
 */
public record NotificationInbox(long unreadCount, List<NotificationItem> items) {
}
