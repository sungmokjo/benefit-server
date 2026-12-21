package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.inquiry.InquiryAnsweredEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 1:1 문의 답변 → 회원 알림함 기록 (INQUIRY_ANSWERED).
 * TODO(푸시 발송 구현 시): 여기서 앱 푸시도 보낸다. 지금은 알림함 기록만 한다.
 */
@Component
public class InquiryAnswerNotifier {

    private final NotificationService notificationService;

    public InquiryAnswerNotifier(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @EventListener
    public void on(InquiryAnsweredEvent event) {
        notificationService.addToInbox(event.memberId(), NotificationType.INQUIRY_ANSWERED,
                "문의에 답변이 등록됐어요", event.inquiryTitle(), null, NotificationDelivery.SENT);
    }
}
