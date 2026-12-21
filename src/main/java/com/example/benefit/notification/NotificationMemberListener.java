package com.example.benefit.notification;

import com.example.benefit.domain.auth.event.MemberLoggedOutEvent;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그아웃·탈퇴 시 알림 데이터 정리 (API-056 처리 규칙, API-026).
 */
@Component
public class NotificationMemberListener {

    private final PushDeviceRepository pushDeviceRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationSettingRepository settingRepository;

    public NotificationMemberListener(PushDeviceRepository pushDeviceRepository,
                                      NotificationRepository notificationRepository,
                                      NotificationSettingRepository settingRepository) {
        this.pushDeviceRepository = pushDeviceRepository;
        this.notificationRepository = notificationRepository;
        this.settingRepository = settingRepository;
    }

    /** 로그아웃: 그 기기의 푸시 토큰만 지운다(토큰을 안 보냈으면 아무것도 안 함). */
    @EventListener
    @Transactional
    public void on(MemberLoggedOutEvent event) {
        if (event.pushToken() != null && !event.pushToken().isBlank()) {
            pushDeviceRepository.deleteByMemberIdAndPushToken(event.memberId(), event.pushToken().trim());
        }
    }

    /** 탈퇴: 기기 토큰·알림함·알림 설정을 모두 지운다. */
    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        pushDeviceRepository.deleteAllByMemberId(event.memberId());
        notificationRepository.deleteAllByMemberId(event.memberId());
        settingRepository.deleteById(event.memberId());
    }
}
