package com.example.benefit;

import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.inquiry.InquiryService;
import com.example.benefit.inquiry.InquiryStatus;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
import com.example.benefit.notification.NotificationCategory;
import com.example.benefit.notification.NotificationDelivery;
import com.example.benefit.notification.NotificationRepository;
import com.example.benefit.notification.NotificationService;
import com.example.benefit.notification.NotificationSettingService;
import com.example.benefit.notification.dto.NotificationReadRequest;
import com.example.benefit.notification.dto.NotificationSettings;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 알림 설정·알림함 (API-052~055), 문의 답변 알림, 탈퇴 정리. 웹 서비스 안의 알림만 쓴다.
 */
@SpringBootTest
@Transactional
@Import(AssumeNotificationConsent.class)
class NotificationTest {

    @Autowired NotificationSettingService settingService;
    @Autowired NotificationService notificationService;
    @Autowired NotificationRepository notificationRepository;
    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired InquiryService inquiryService;

    private static NotificationSettingsUpdateRequest request(List<Integer> offsets, boolean inquiryAnswered) {
        return new NotificationSettingsUpdateRequest(
                new NotificationSettingsUpdateRequest.DeadlineAlerts(true, offsets),
                false,
                NewPolicyDigest.WEEKLY,
                new NotificationSettingsUpdateRequest.Categories(true, true, true, false, inquiryAnswered));
    }

    @Test
    void settings_default_then_update() {
        NotificationSettings defaults = settingService.get(1L);
        assertThat(defaults.deadlineAlerts().offsets()).containsExactly(7, 3, 1);
        assertThat(defaults.newPolicyDigest()).isEqualTo(NewPolicyDigest.DAILY);
        assertThat(defaults.categories().policyChanged()).isTrue();

        NotificationSettings saved = settingService.update(1L, request(List.of(1, 7, 7), true));

        assertThat(saved.deadlineAlerts().offsets()).containsExactly(7, 1);
        assertThat(settingService.get(1L).newPolicyDigest()).isEqualTo(NewPolicyDigest.WEEKLY);
        assertThat(settingService.get(1L).categories().policyChanged()).isFalse();
    }

    @Test
    void settings_reject_invalid_offsets() {
        assertThatThrownBy(() -> settingService.update(1L, request(List.of(5), true))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settingService.update(1L, request(List.of(), true))).isInstanceOf(ApiException.class);
    }

    @Test
    void inbox_filters_counts_and_marks_read_only_own() {
        Long deadline = notificationService.addToInbox(10L, NotificationType.DEADLINE, "마감 D-3", "곧 끝나요", 100L, NotificationDelivery.SENT);
        notificationService.addToInbox(10L, NotificationType.NEW_MATCH, "새 정책", "1개", null, NotificationDelivery.SENT);
        Long others = notificationService.addToInbox(99L, NotificationType.DEADLINE, "남의 알림", "x", null, NotificationDelivery.SENT);

        NotificationService.InboxPage all = notificationService.inbox(10L, null, false, 0, 20);
        assertThat(all.inbox().unreadCount()).isEqualTo(2);
        assertThat(all.inbox().items()).hasSize(2);
        assertThat(notificationService.inbox(10L, NotificationType.DEADLINE, false, 0, 20).inbox().items())
                .singleElement().satisfies(i -> {
                    assertThat(i.notificationId()).isEqualTo(deadline);
                    assertThat(i.category()).isEqualTo(NotificationCategory.APPLICATION_SCHEDULE);
                });

        var read = notificationService.markRead(10L, new NotificationReadRequest(List.of(deadline, others), false));
        assertThat(read.updated()).isEqualTo(1);
        assertThat(read.unreadCount()).isEqualTo(1);

        assertThat(notificationService.markRead(10L, new NotificationReadRequest(null, true)).unreadCount()).isZero();
        assertThat(notificationService.inbox(99L, null, true, 0, 20).inbox().unreadCount()).isEqualTo(1);
        assertThatThrownBy(() -> notificationService.markRead(10L, new NotificationReadRequest(List.of(), false)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void inquiry_answer_notifies_once_and_respects_category_setting() {
        var first = inquiryService.create(20L, new InquiryCreateRequest("ETC", "로그인이 안 돼요", "내용"));
        var answered = inquiryService.answer(first.inquiryId(), "확인해 볼게요");
        inquiryService.answer(first.inquiryId(), "수정된 답변");

        assertThat(answered.status()).isEqualTo(InquiryStatus.ANSWERED);
        assertThat(notificationService.inbox(20L, NotificationType.INQUIRY_ANSWERED, false, 0, 20).inbox().items())
                .singleElement()
                .satisfies(n -> assertThat(n.body()).isEqualTo("로그인이 안 돼요"));

        settingService.update(30L, request(List.of(7), false));
        var second = inquiryService.create(30L, new InquiryCreateRequest("ETC", "문의", "내용"));
        inquiryService.answer(second.inquiryId(), "답변");
        assertThat(notificationService.inbox(30L, NotificationType.INQUIRY_ANSWERED, false, 0, 20).inbox().items()).isEmpty();
    }

    @Test
    void withdrawal_clears_inbox_and_settings() {
        settingService.update(40L, request(List.of(7), true));
        notificationService.addToInbox(40L, NotificationType.DEADLINE, "t", "b", null, NotificationDelivery.SENT);

        eventPublisher.publishEvent(new MemberWithdrawnEvent(40L));

        assertThat(notificationRepository.countByMemberIdAndReadAtIsNull(40L)).isZero();
        assertThat(settingService.get(40L).newPolicyDigest()).isEqualTo(NewPolicyDigest.DAILY);
    }
}
