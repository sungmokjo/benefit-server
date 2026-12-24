package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.privacy.PrivacySuspensionProcessedEvent;
import com.example.benefit.privacy.SuspensionRequestStatus;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 개인정보 처리 정지 요청의 결과 → 회원 알림함 기록 (PRIVACY_REQUEST_PROCESSED).
 * 회원이 낸 요청의 결과를 알리는 통지라 알림 설정·수신 동의와 상관없이 남긴다.
 */
@Component
public class SuspensionResultNotifier {

    private final NotificationService notificationService;

    public SuspensionResultNotifier(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @EventListener
    public void on(PrivacySuspensionProcessedEvent event) {
        boolean completed = event.result() == SuspensionRequestStatus.COMPLETED;
        notificationService.addToInbox(event.memberId(), NotificationType.PRIVACY_REQUEST_PROCESSED,
                completed ? "개인정보 처리를 정지했어요" : "개인정보 처리 정지 요청을 받아들이지 못했어요",
                completed ? "저장한 상황 정보로 하던 맞춤 판정과 새 맞춤 정책 알림을 멈췄어요. 자세한 내용은 마이페이지의 개인정보 관리에서 볼 수 있어요."
                        : "이유는 마이페이지의 개인정보 관리에서 볼 수 있어요.",
                null, NotificationDelivery.SENT);
    }
}
