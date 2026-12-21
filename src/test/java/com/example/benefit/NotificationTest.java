package com.example.benefit;

import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.event.MemberLoggedOutEvent;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.notification.NotificationDelivery;
import com.example.benefit.notification.NotificationRepository;
import com.example.benefit.notification.NotificationService;
import com.example.benefit.notification.NotificationSettingService;
import com.example.benefit.notification.PushDeviceRepository;
import com.example.benefit.notification.PushPlatform;
import com.example.benefit.notification.dto.NotificationReadRequest;
import com.example.benefit.notification.dto.NotificationSettings;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import com.example.benefit.notification.dto.PushDeviceRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 알림 설정·알림함·푸시 기기 (API-052~056)와 로그아웃·탈퇴 정리.
 */
@SpringBootTest
@Transactional
class NotificationTest {

    @Autowired NotificationSettingService settingService;
    @Autowired NotificationService notificationService;
    @Autowired NotificationRepository notificationRepository;
    @Autowired PushDeviceRepository pushDeviceRepository;
    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired ConsentRepository consentRepository;

    /** 알림을 켜려면 알림 수신 동의(ONB-02)가 있어야 해서, 회원 1은 동의한 상태로 둔다. */
    @BeforeEach
    void agreeToNotifications() {
        consentRepository.append(1L, ConsentType.NOTIFICATION, LocalDate.of(2026, 12, 1), true, LocalDateTime.now());
    }

    private static NotificationSettingsUpdateRequest request(List<Integer> offsets, String quietStart) {
        return new NotificationSettingsUpdateRequest(
                new NotificationSettingsUpdateRequest.Channels(true),
                new NotificationSettingsUpdateRequest.QuietHours(true, quietStart, "08:00"),
                new NotificationSettingsUpdateRequest.DeadlineAlerts(true, offsets),
                false,
                NewPolicyDigest.WEEKLY);
    }

    @Test
    void settings_default_then_update() {
        NotificationSettings defaults = settingService.get(1L);
        assertThat(defaults.channels().push()).isTrue();
        assertThat(defaults.deadlineAlerts().offsets()).containsExactly(7, 3, 1);
        assertThat(defaults.newPolicyDigest()).isEqualTo(NewPolicyDigest.DAILY);

        NotificationSettings saved = settingService.update(1L, request(List.of(1, 7, 7), "22:30"));

        assertThat(saved.deadlineAlerts().offsets()).containsExactly(7, 1);
        assertThat(saved.quietHours().start()).isEqualTo("22:30");
        assertThat(settingService.get(1L).newPolicyDigest()).isEqualTo(NewPolicyDigest.WEEKLY);
    }

    @Test
    void settings_cannot_turn_on_without_notification_consent() {
        assertThat(settingService.get(2L).notificationConsent()).isFalse();
        assertThatThrownBy(() -> settingService.update(2L, request(List.of(7), "22:00")))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOTIFICATION_CONSENT_REQUIRED));
    }

    @Test
    void settings_reject_invalid_offsets_and_same_quiet_hours() {
        assertThatThrownBy(() -> settingService.update(1L, request(List.of(5), "21:00"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settingService.update(1L, request(List.of(), "21:00"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settingService.update(1L, request(List.of(7), "08:00"))).isInstanceOf(ApiException.class);
    }

    @Test
    void inbox_filters_counts_and_marks_read_only_own() {
        Long deadline = notificationService.addToInbox(10L, NotificationType.DEADLINE, "마감 D-3", "곧 끝나요", 100L, NotificationDelivery.SENT);
        notificationService.addToInbox(10L, NotificationType.NEW_MATCH, "새 정책", "1개", null, NotificationDelivery.FAILED_INBOX_ONLY);
        Long others = notificationService.addToInbox(99L, NotificationType.DEADLINE, "남의 알림", "x", null, NotificationDelivery.SENT);

        NotificationService.InboxPage all = notificationService.inbox(10L, null, false, 0, 20);
        assertThat(all.inbox().unreadCount()).isEqualTo(2);
        assertThat(all.inbox().items()).hasSize(2);
        assertThat(notificationService.inbox(10L, NotificationType.DEADLINE, false, 0, 20).inbox().items())
                .singleElement().satisfies(i -> assertThat(i.notificationId()).isEqualTo(deadline));

        var read = notificationService.markRead(10L, new NotificationReadRequest(List.of(deadline, others), false));
        assertThat(read.updated()).isEqualTo(1);
        assertThat(read.unreadCount()).isEqualTo(1);
        assertThat(notificationService.inbox(10L, null, true, 0, 20).inbox().items()).hasSize(1);

        assertThat(notificationService.markRead(10L, new NotificationReadRequest(null, true)).unreadCount()).isZero();
        assertThat(notificationService.inbox(99L, null, true, 0, 20).inbox().unreadCount()).isEqualTo(1);
        assertThatThrownBy(() -> notificationService.markRead(10L, new NotificationReadRequest(List.of(), false)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void push_device_upsert_and_cleanup_on_logout_and_withdrawal() {
        Long first = notificationService.registerDevice(10L, new PushDeviceRequest(PushPlatform.ANDROID, "tok-1", "1.0.0")).deviceId();
        Long again = notificationService.registerDevice(10L, new PushDeviceRequest(PushPlatform.ANDROID, "tok-1", "1.0.1")).deviceId();
        assertThat(again).isEqualTo(first);
        notificationService.registerDevice(10L, new PushDeviceRequest(PushPlatform.IOS, "tok-2", null));

        eventPublisher.publishEvent(new MemberLoggedOutEvent(10L, "tok-1"));
        assertThat(pushDeviceRepository.findByMemberId(10L)).extracting("pushToken").containsExactly("tok-2");

        notificationService.addToInbox(10L, NotificationType.DEADLINE, "t", "b", null, NotificationDelivery.SENT);
        eventPublisher.publishEvent(new MemberWithdrawnEvent(10L));
        assertThat(pushDeviceRepository.findByMemberId(10L)).isEmpty();
        assertThat(notificationRepository.countByMemberIdAndReadAtIsNull(10L)).isZero();
    }
}
