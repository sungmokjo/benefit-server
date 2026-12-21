package com.example.benefit.notification;

import com.example.benefit.notification.dto.NotificationSettings;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;

/**
 * 알림 설정 서비스 계약 (NTF-02·03).
 */
public interface NotificationSettingService {

    /** API-052: 알림 설정 조회. 저장한 적 없으면 기본값. */
    NotificationSettings get(Long memberId);

    /** API-053: 알림 설정 통째로 저장. 알림 수신 미동의인데 채널을 켜면 403 NOTIFICATION_CONSENT_REQUIRED. */
    NotificationSettings update(Long memberId, NotificationSettingsUpdateRequest request);
}
