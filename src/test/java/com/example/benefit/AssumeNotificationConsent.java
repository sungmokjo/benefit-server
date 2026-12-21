package com.example.benefit;

import com.example.benefit.notification.NotificationConsentReader;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 알림 기능 테스트용 설정. 모든 회원이 알림 수신 동의(ONB-02)를 한 것으로 본다.
 * 실제 동의 이력과 연결되는지는 ConsentApiTest가 확인한다.
 */
@TestConfiguration(proxyBeanMethods = false)
class AssumeNotificationConsent {

    @Bean
    @Primary
    NotificationConsentReader assumeNotificationConsent() {
        return NotificationConsentReader.ASSUME_CONSENTED;
    }
}
