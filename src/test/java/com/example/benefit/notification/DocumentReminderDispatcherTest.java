package com.example.benefit.notification;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.application.ApplicationRepository;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.document.dto.PolicyDocumentChecklistResponse;
import com.example.benefit.domain.document.dto.Readiness;
import com.example.benefit.domain.document.service.PolicyDocumentService;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.notification.dto.NotificationItem;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

/**
 * 서류 준비 알림: 마감 D-5 10시 이후 한 번, 체크리스트 미완료일 때만, 관심·신청 중 정책, 설정 끄면 안 보냄.
 * 체크리스트(서류 기능)는 준비율만 쓰므로 가짜로 둔다.
 */
@SpringBootTest
@Transactional
class DocumentReminderDispatcherTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class AssumeConsent {
        @Bean
        @Primary
        NotificationConsentReader assumeConsent() {
            return NotificationConsentReader.ASSUME_CONSENTED;
        }
    }

    private static final long MEMBER = 81L;
    /** 마감 2026-12-27 18:00 → D-5는 12-22. */
    private static final LocalDateTime DEADLINE = LocalDateTime.of(2026, 12, 27, 18, 0);
    private static final OffsetDateTime D5_1030 = OffsetDateTime.of(2026, 12, 22, 10, 30, 0, 0, ZoneOffset.ofHours(9));

    @MockitoBean PolicyDocumentService policyDocumentService;
    @Autowired DocumentReminderDispatcher dispatcher;
    @Autowired FavoriteService favoriteService;
    @Autowired ApplicationRepository applicationRepository;
    @Autowired NotificationService notificationService;
    @Autowired NotificationSettingService settingService;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void reminds_once_on_d5_when_checklist_incomplete() {
        insertPolicy(1L, DEADLINE);
        favoriteService.save(MEMBER, 1L);
        readiness(1L, 1, 3);

        assertThat(dispatcher.dispatch(D5_1030.withHour(9))).isZero();
        assertThat(dispatcher.dispatch(D5_1030)).isEqualTo(1);
        assertThat(dispatcher.dispatch(D5_1030.plusHours(2))).isZero();
        assertThat(dispatcher.dispatch(D5_1030.plusDays(1))).isZero();

        assertThat(inbox()).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("서류를 준비해 주세요");
            assertThat(n.body()).contains("정책1", "12월 27일 18:00", "2개");
        });
    }

    @Test
    void skips_complete_or_empty_checklists_and_covers_applying_policies() {
        insertPolicy(1L, DEADLINE);
        insertPolicy(2L, DEADLINE);
        insertPolicy(3L, DEADLINE);
        insertPolicy(4L, DEADLINE);
        favoriteService.save(MEMBER, 1L);
        favoriteService.save(MEMBER, 2L);
        applicationRepository.save(ApplicationEntity.create(MEMBER, 3L, ApplicationStatus.PREPARING, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 4L, ApplicationStatus.NOT_SELECTED, null, null));
        readiness(1L, 3, 3);
        readiness(2L, 0, 0);
        readiness(3L, 0, 2);
        readiness(4L, 0, 2);

        assertThat(dispatcher.dispatch(D5_1030)).isEqualTo(1);
        assertThat(inbox()).singleElement().satisfies(n -> assertThat(n.policyId()).isEqualTo(3L));
    }

    @Test
    void document_reminder_setting_off_sends_nothing() {
        insertPolicy(1L, DEADLINE);
        favoriteService.save(MEMBER, 1L);
        readiness(1L, 0, 2);
        settingService.update(MEMBER, new NotificationSettingsUpdateRequest(
                new NotificationSettingsUpdateRequest.DeadlineAlerts(true, List.of(7, 3, 1)), false, NewPolicyDigest.DAILY,
                new NotificationSettingsUpdateRequest.Categories(true, true, true, true, true)));

        assertThat(dispatcher.dispatch(D5_1030)).isZero();
    }

    private void readiness(long policyId, int checked, int total) {
        given(policyDocumentService.getChecklist(eq(policyId), anyLong()))
                .willReturn(new PolicyDocumentChecklistResponse(policyId, List.of(), Readiness.of(checked, total)));
    }

    private List<NotificationItem> inbox() {
        return notificationService.inbox(MEMBER, NotificationType.DOCUMENT_REMINDER, false, 0, 20).inbox().items();
    }

    private void insertPolicy(long id, LocalDateTime end) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_end_at, apply_always_open, amount_exact, updated_at)
                VALUES (?, ?, ?, FALSE, FALSE, ?)
                """, id, "정책" + id, end, KstTime.now().toLocalDateTime());
    }
}
