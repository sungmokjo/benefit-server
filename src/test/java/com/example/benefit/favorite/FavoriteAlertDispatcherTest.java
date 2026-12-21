package com.example.benefit.favorite;

import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.notification.NotificationConsentReader;
import com.example.benefit.notification.NotificationDispatchRepository;
import com.example.benefit.notification.NotificationService;
import com.example.benefit.notification.NotificationSettingService;
import com.example.benefit.notification.dto.NotificationItem;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 관심 정책 알림 주기 작업: 신청 시작·마감 D-n(당일 10시 이후 한 번), 내용 변경, 분류 설정, 탈퇴 정리.
 */
@SpringBootTest
@Transactional
class FavoriteAlertDispatcherTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class AssumeConsent {
        @Bean
        @Primary
        NotificationConsentReader assumeConsent() {
            return NotificationConsentReader.ASSUME_CONSENTED;
        }
    }

    private static final long MEMBER = 21L;
    private static final long OTHER = 22L;

    @Autowired FavoriteAlertDispatcher alertDispatcher;
    @Autowired FavoriteService favoriteService;
    @Autowired NotificationService notificationService;
    @Autowired NotificationSettingService settingService;
    @Autowired NotificationDispatchRepository dispatchRepository;
    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired ApplicationContext context;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;

    @Test
    void sends_start_and_deadline_alerts_once_from_10am() {
        insertPolicy(1L, LocalDateTime.of(2026, 12, 24, 9, 0), LocalDateTime.of(2026, 12, 25, 18, 0));
        favoriteService.save(MEMBER, 1L);

        assertThat(alertDispatcher.dispatch(at(2026, 12, 22, 9, 30))).isZero();
        assertThat(alertDispatcher.dispatch(at(2026, 12, 22, 10, 5))).isEqualTo(1);
        assertThat(alertDispatcher.dispatch(at(2026, 12, 22, 15, 0))).isZero();

        List<NotificationItem> deadline = inbox(MEMBER, NotificationType.DEADLINE);
        assertThat(deadline).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("마감 D-3");
            assertThat(n.body()).contains("정책1", "3일", "12월 25일 18:00");
        });

        assertThat(alertDispatcher.dispatch(at(2026, 12, 24, 10, 0))).isEqualTo(2);
        assertThat(inbox(MEMBER, NotificationType.APPLY_START)).hasSize(1);
        assertThat(inbox(MEMBER, NotificationType.DEADLINE)).hasSize(2);
    }

    @Test
    void sends_policy_changed_once_per_change() {
        insertPolicy(1L, null, LocalDateTime.of(2027, 3, 1, 18, 0));
        favoriteService.save(MEMBER, 1L);
        assertThat(alertDispatcher.dispatch(at(2026, 12, 22, 11, 0))).isZero();

        entityManager.flush();
        jdbcTemplate.update("UPDATE policies SET updated_at = ? WHERE id = 1", KstTime.now().toLocalDateTime().plusHours(1));
        entityManager.clear();

        assertThat(alertDispatcher.dispatch(at(2026, 12, 22, 12, 0))).isEqualTo(1);
        assertThat(alertDispatcher.dispatch(at(2026, 12, 22, 13, 0))).isZero();
        assertThat(inbox(MEMBER, NotificationType.POLICY_CHANGED)).singleElement()
                .satisfies(n -> assertThat(n.title()).isEqualTo("관심 정책 내용이 바뀌었어요"));
    }

    @Test
    void respects_category_setting_and_cleans_up_on_withdrawal() {
        insertPolicy(1L, null, LocalDateTime.of(2026, 12, 25, 18, 0));
        favoriteService.save(MEMBER, 1L);
        favoriteService.save(OTHER, 1L);
        settingService.update(OTHER, new NotificationSettingsUpdateRequest(
                new NotificationSettingsUpdateRequest.DeadlineAlerts(true, List.of(7, 3, 1)), true, NewPolicyDigest.DAILY,
                new NotificationSettingsUpdateRequest.Categories(false, true, true, true, true)));

        assertThat(alertDispatcher.dispatch(at(2026, 12, 22, 10, 0))).isEqualTo(1);
        assertThat(inbox(OTHER, NotificationType.DEADLINE)).isEmpty();

        eventPublisher.publishEvent(new MemberWithdrawnEvent(MEMBER));
        assertThat(dispatchRepository.findAll()).extracting(d -> d.getMemberId()).doesNotContain(MEMBER);
    }

    @Test
    void jobs_are_off_when_scheduler_disabled() {
        assertThat(context.getBeanNamesForType(FavoriteAlertJob.class)).isEmpty();
    }

    private List<NotificationItem> inbox(long memberId, NotificationType type) {
        return notificationService.inbox(memberId, type, false, 0, 20).inbox().items();
    }

    private static OffsetDateTime at(int y, int m, int d, int h, int min) {
        return OffsetDateTime.of(y, m, d, h, min, 0, 0, ZoneOffset.ofHours(9));
    }

    private void insertPolicy(long id, LocalDateTime start, LocalDateTime end) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_start_at, apply_end_at, apply_always_open, amount_exact, updated_at)
                VALUES (?, ?, ?, ?, FALSE, FALSE, ?)
                """, id, "정책" + id, start, end, KstTime.now().toLocalDateTime());
    }
}
