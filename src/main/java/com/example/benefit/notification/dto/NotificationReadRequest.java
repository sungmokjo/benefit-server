package com.example.benefit.notification.dto;

import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * API-055 읽음 처리 요청. all=true면 전체, 아니면 notificationIds(100개까지)만.
 */
public record NotificationReadRequest(@Size(max = 100) List<Long> notificationIds, Boolean all) {
}
