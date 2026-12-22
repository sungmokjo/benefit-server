package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주기 작업용 알림 기록기. 같은 회원·같은 키로는 한 번만 알림함에 넣는다.
 * 보내지 않고 '본 것'으로만 남길 때는 {@link #markSeen}.
 */
@Component
public class NotificationDispatcher {

    private final NotificationDispatchRepository dispatchRepository;
    private final NotificationService notificationService;

    public NotificationDispatcher(NotificationDispatchRepository dispatchRepository,
                                  NotificationService notificationService) {
        this.dispatchRepository = dispatchRepository;
        this.notificationService = notificationService;
    }

    /** 처음이면 알림함에 넣고 true, 이미 보낸 키면 false. */
    @Transactional
    public boolean sendOnce(Long memberId, String dedupeKey, NotificationType type, String title, String body,
                            Long policyId) {
        if (dispatchRepository.existsByMemberIdAndDedupeKey(memberId, dedupeKey)) {
            return false;
        }
        dispatchRepository.save(NotificationDispatchEntity.of(memberId, dedupeKey));
        notificationService.addToInbox(memberId, type, title, body, policyId, NotificationDelivery.SENT);
        return true;
    }

    /** 알림 없이 키만 기록한다(이미 있으면 그대로). */
    @Transactional
    public void markSeen(Long memberId, String dedupeKey) {
        if (!dispatchRepository.existsByMemberIdAndDedupeKey(memberId, dedupeKey)) {
            dispatchRepository.save(NotificationDispatchEntity.of(memberId, dedupeKey));
        }
    }
}
