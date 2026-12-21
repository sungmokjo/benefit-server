package com.example.benefit.notification;

/**
 * 알림 수신 동의(ONB-02, ConsentType.NOTIFICATION) 여부를 읽는다.
 * 동의 담당 쪽에서 이 인터페이스를 구현한 빈을 등록하면 그 값을 쓴다.
 * 구현이 없으면 동의한 것으로 본다({@link #ASSUME_CONSENTED}) — 동의 기능이 붙기 전 개발용.
 */
public interface NotificationConsentReader {

    NotificationConsentReader ASSUME_CONSENTED = memberId -> true;

    boolean hasNotificationConsent(Long memberId);
}
