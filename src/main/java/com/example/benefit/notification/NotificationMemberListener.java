package com.example.benefit.notification;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴 시 알림 데이터 정리 (API-026).
 */
@Component
public class NotificationMemberListener {

    private final NotificationRepository notificationRepository;
    private final NotificationSettingRepository settingRepository;

    public NotificationMemberListener(NotificationRepository notificationRepository,
                                      NotificationSettingRepository settingRepository) {
        this.notificationRepository = notificationRepository;
        this.settingRepository = settingRepository;
    }

    /** 탈퇴: 알림함·알림 설정을 모두 지운다. */
    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        notificationRepository.deleteAllByMemberId(event.memberId());
        settingRepository.deleteById(event.memberId());
    }
}
