package com.example.benefit;

import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.domain.auth.event.MemberLoggedOutEvent;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.inquiry.InquiryService;
import com.example.benefit.inquiry.InquiryStatus;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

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
    @Autowired InquiryService inquiryService;

    private static NotificationSettingsUpdateRequest request(List<Integer> offsets, String quietStart) {
        return request(offsets, quietStart, true);
    }

    private static NotificationSettingsUpdateRequest request(List<Integer> offsets, String quietStart,
                                                             boolean inquiryAnswered) {
        return new NotificationSettingsUpdateRequest(
                new NotificationSettingsUpdateRequest.Channels(true),
                new NotificationSettingsUpdateRequest.QuietHours(true, quietStart, "08:00"),
                new NotificationSettingsUpdateRequest.DeadlineAlerts(true, offsets),
                false,
                NewPolicyDigest.WEEKLY,
                new NotificationSettingsUpdateRequest.Categories(true, true, true, false, inquiryAnswered));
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
        assertThat(defaults.categories().policyChanged()).isTrue();
        assertThat(settingService.get(1L).categories().policyChanged()).isFalse();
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

    @Test
    void first_inquiry_answer_adds_inbox_notification_once() {
        var inquiry = inquiryService.create(20L, new InquiryCreateRequest("ETC", "로그인이 안 돼요", "내용"));

        var answered = inquiryService.answer(inquiry.inquiryId(), "확인해 볼게요");
        inquiryService.answer(inquiry.inquiryId(), "수정된 답변");

        assertThat(answered.status()).isEqualTo(InquiryStatus.ANSWERED);
        assertThat(notificationService.inbox(20L, NotificationType.INQUIRY_ANSWERED, false, 0, 20).inbox().items())
                .singleElement()
                .satisfies(n -> assertThat(n.body()).isEqualTo("로그인이 안 돼요"));
        assertThat(inquiryService.adminList(InquiryStatus.ANSWERED, 0, 20).items())
                .anySatisfy(i -> assertThat(i.answer()).isEqualTo("수정된 답변"));
    }

    @Test
    void inbox_item_has_screen_category_and_turned_off_category_is_not_recorded() {
        notificationService.addToInbox(30L, NotificationType.DOCUMENT_REMINDER, "서류", "b", 1L, NotificationDelivery.SENT);
        assertThat(notificationService.inbox(30L, null, false, 0, 20).inbox().items())
                .singleElement()
                .satisfies(n -> assertThat(n.category()).isEqualTo(com.example.benefit.notification.NotificationCategory.EXTRA_DEADLINE));

        settingService.update(30L, request(List.of(7), "21:00", false));
        var inquiry = inquiryService.create(30L, new InquiryCreateRequest("ETC", "문의", "내용"));
        inquiryService.answer(inquiry.inquiryId(), "답변");

        assertThat(notificationService.inbox(30L, NotificationType.INQUIRY_ANSWERED, false, 0, 20).inbox().items()).isEmpty();
    }
}
