package com.example.benefit.notification.dto;

/**
 * API-055 응답: 처리한 수, 남은 안 읽은 수.
 */
public record NotificationReadResponse(int updated, long unreadCount) {
}
