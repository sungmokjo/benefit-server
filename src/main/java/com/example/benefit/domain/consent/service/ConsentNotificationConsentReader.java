package com.example.benefit.domain.consent.service;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.notification.NotificationConsentReader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 알림 쪽(NTF)이 묻는 '맞춤 알림 수신' 동의 여부를 동의 이력으로 답한다(ONB-02).
 * 알림 설정(API-052·053)의 notificationConsent가 이 값이고, false면 알림을 켤 수 없다.
 * 가장 최근 이력이 동의일 때만 true라서 동의한 적이 없거나 철회했으면 false다.
 */
@Component
@RequiredArgsConstructor
class ConsentNotificationConsentReader implements NotificationConsentReader {

    private final ConsentService consentService;

    @Override
    public boolean hasNotificationConsent(Long memberId) {
        return consentService.hasAgreed(memberId, ConsentType.NOTIFICATION);
    }
}
