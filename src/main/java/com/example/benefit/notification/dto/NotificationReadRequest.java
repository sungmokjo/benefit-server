package com.example.benefit.notification.dto;

import java.util.List;

/**
 * API-055 읽음 처리 요청. all=true면 전체, 아니면 notificationIds만.
 */
public record NotificationReadRequest(List<Long> notificationIds, Boolean all) {
}
