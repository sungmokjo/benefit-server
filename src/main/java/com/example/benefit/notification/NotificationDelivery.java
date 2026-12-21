package com.example.benefit.notification;

/**
 * 알림 발송 결과 (API-054 items[].delivery).
 */
public enum NotificationDelivery {
    SENT,               // 발송 성공
    FAILED_INBOX_ONLY   // 3회 재시도 실패 — 알림함에만 남김
}
