package com.example.benefit.favorite;

import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.favorite.dto.FavoriteItem;
import com.example.benefit.favorite.dto.FavoriteSaveResponse;
import com.example.benefit.notification.NotificationConsentReader;
import com.example.benefit.notification.dto.NotificationSettings;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 관심 정책 (API-048~050)과 저장 시 예약 알림 계산, 탈퇴 정리.
 */
@SpringBootTest
@Transactional
class FavoriteTest {

    /** 알림 수신 동의(ONB-02)가 붙어도 이 테스트는 동의한 회원으로 본다. 미동의는 planner 테스트에서 확인한다. */
    @TestConfiguration(proxyBeanMethods = false)
    static class AssumeConsent {
        @Bean
        @Primary
        NotificationConsentReader assumeConsent() {
            return NotificationConsentReader.ASSUME_CONSENTED;
        }
    }

    private static final long MEMBER = 7L;
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 21, 12, 0, 0, 0, ZoneOffset.ofHours(9));

    @Autowired FavoriteService favoriteService;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;
    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired JsonMapper jsonMapper;

    @Test
    void save_is_idempotent_and_remove_too() {
        insertPolicy(1L, "정책1", KstTime.now().toLocalDateTime().plusDays(10), false);

        FavoriteSaveResponse first = favoriteService.save(MEMBER, 1L);
        favoriteService.save(MEMBER, 1L);

        assertThat(first.favorite()).isTrue();
        assertThat(favoriteService.count(MEMBER)).isEqualTo(1);
        assertThat(favoriteService.favoritePolicyIds(MEMBER, List.of(1L, 2L))).containsExactly(1L);

        favoriteService.remove(MEMBER, 1L);
        favoriteService.remove(MEMBER, 1L);
        assertThat(favoriteService.count(MEMBER)).isZero();
    }

    @Test
    void save_unknown_policy_is_404() {
        assertThatThrownBy(() -> favoriteService.save(MEMBER, 9999L))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.POLICY_NOT_FOUND));
    }

    @Test
    void list_sorts_by_deadline_and_marks_changed_and_unavailable() {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        insertPolicy(1L, "나중 마감", now.plusDays(20), false);
        insertPolicy(2L, "곧 마감", now.plusDays(3), false);
        insertPolicy(3L, "상시", null, true);
        insertPolicy(4L, "마감 지남", now.minusDays(2), false);
        insertPolicy(5L, "사라질 정책", now.plusDays(1), false);
        for (long id = 1; id <= 5; id++) {
            favoriteService.save(MEMBER, id);
        }
        entityManager.flush();
        jdbcTemplate.update("UPDATE policies SET updated_at = ? WHERE id = 1", now.plusMinutes(5));
        jdbcTemplate.update("DELETE FROM policies WHERE id = 5");
        entityManager.clear();

        List<FavoriteItem> items = favoriteService.list(MEMBER, FavoriteSort.DEADLINE, 0, 20).list().items();

        assertThat(items).extracting(i -> i.card().policyId()).containsExactly(2L, 1L, 3L, 4L, 5L);
        FavoriteItem soon = items.get(0);
        assertThat(soon.card().dDay()).isEqualTo(3);
        assertThat(soon.card().deadlineSoon()).isTrue();
        assertThat(soon.card().isFavorite()).isTrue();
        assertThat(items.get(1).card().contentChanged()).isTrue();
        assertThat(items.get(1).card().deadlineSoon()).isFalse();
        assertThat(items.get(2).card().dDay()).isNull();
        assertThat(items.get(3).card().dDay()).isNull();
        assertThat(items.get(4).available()).isFalse();
        assertThat(items.get(4).card().name()).isEqualTo("사라질 정책");
        assertThat(items.subList(0, 4)).allSatisfy(i -> assertThat(i.available()).isTrue());
    }

    @Test
    void list_sorts_by_saved_at_and_pages() {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        for (long id = 1; id <= 3; id++) {
            insertPolicy(id, "정책" + id, now.plusDays(id), false);
            favoriteService.save(MEMBER, id);
        }
        entityManager.flush();
        jdbcTemplate.update("UPDATE favorites SET saved_at = ? WHERE policy_id = 1", now.minusDays(1));
        jdbcTemplate.update("UPDATE favorites SET saved_at = ? WHERE policy_id = 2", now.minusDays(3));
        jdbcTemplate.update("UPDATE favorites SET saved_at = ? WHERE policy_id = 3", now.minusDays(2));
        entityManager.clear();

        FavoriteService.ListPage first = favoriteService.list(MEMBER, FavoriteSort.SAVED_AT, 0, 2);
        FavoriteService.ListPage second = favoriteService.list(MEMBER, FavoriteSort.SAVED_AT, 1, 2);

        assertThat(first.list().items()).extracting(i -> i.card().policyId()).containsExactly(1L, 3L);
        assertThat(second.list().items()).extracting(i -> i.card().policyId()).containsExactly(2L);
        assertThat(first.meta().totalElements()).isEqualTo(3);
        assertThat(first.meta().totalPages()).isEqualTo(2);
    }

    @Test
    void item_json_puts_card_fields_at_top_level() {
        insertPolicy(1L, "정책1", KstTime.now().toLocalDateTime().plusDays(10), false);
        favoriteService.save(MEMBER, 1L);

        FavoriteItem item = favoriteService.list(MEMBER, FavoriteSort.DEADLINE, 0, 20).list().items().get(0);
        String json = jsonMapper.writeValueAsString(item);

        assertThat(json).contains("\"policyId\":1", "\"name\":\"정책1\"", "\"savedAt\"", "\"available\":true")
                .doesNotContain("\"card\"");
    }

    @Test
    void withdrawal_clears_favorites() {
        insertPolicy(1L, "정책1", KstTime.now().toLocalDateTime().plusDays(10), false);
        favoriteService.save(MEMBER, 1L);

        eventPublisher.publishEvent(new MemberWithdrawnEvent(MEMBER));

        assertThat(favoriteService.count(MEMBER)).isZero();
    }

    // ---- 저장 시 예약 알림 계산 (현재 시각 고정) ----

    @Test
    void planner_start_and_deadline_offsets_skip_past() {
        var plan = FavoriteAlertPlanner.plan(
                LocalDateTime.of(2026, 12, 24, 9, 0), LocalDateTime.of(2026, 12, 25, 18, 0), false,
                settings(true, true, true, List.of(7, 3, 1)), NOW);

        assertThat(plan.skippedReason()).isNull();
        // D-7(12/18)은 지났고, 시작(12/24) → D-3(12/22) → D-1(12/24) 순
        assertThat(plan.alerts()).extracting(FavoriteSaveResponse.ScheduledAlert::type, FavoriteSaveResponse.ScheduledAlert::offsetDays)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(NotificationType.DEADLINE, 3),
                        org.assertj.core.groups.Tuple.tuple(NotificationType.APPLY_START, null),
                        org.assertj.core.groups.Tuple.tuple(NotificationType.DEADLINE, 1));
        assertThat(plan.alerts().get(0).sendAt())
                .isEqualTo(OffsetDateTime.of(2026, 12, 22, 10, 0, 0, 0, ZoneOffset.ofHours(9)));
    }

    @Test
    void planner_skip_reasons() {
        LocalDateTime end = LocalDateTime.of(2027, 1, 7, 18, 0);

        assertThat(FavoriteAlertPlanner.plan(null, end, false, settings(false, true, true, List.of(7)), NOW).skippedReason())
                .isEqualTo(FavoriteAlertPlanner.CONSENT_OFF);
        assertThat(FavoriteAlertPlanner.plan(null, null, true, settings(true, true, true, List.of(7)), NOW).skippedReason())
                .isEqualTo(FavoriteAlertPlanner.NO_SCHEDULE);

        var categoryOff = FavoriteAlertPlanner.plan(null, end, false, settings(true, false, true, List.of(7)), NOW);
        assertThat(categoryOff.alerts()).isEmpty();
        assertThat(categoryOff.skippedReason()).isNull();

        var deadlineOff = FavoriteAlertPlanner.plan(null, end, false, settings(true, true, false, List.of(7)), NOW);
        assertThat(deadlineOff.alerts()).isEmpty();
    }

    private static NotificationSettings settings(boolean consent, boolean applicationSchedule,
                                                 boolean deadlineAlerts, List<Integer> offsets) {
        return new NotificationSettings(
                new NotificationSettings.DeadlineAlerts(deadlineAlerts, offsets),
                true,
                NewPolicyDigest.DAILY,
                new NotificationSettings.Categories(applicationSchedule, true, true, true, true),
                consent);
    }

    private void insertPolicy(long id, String name, LocalDateTime applyEndAt, boolean alwaysOpen) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, organization, policy_type, apply_end_at, apply_always_open,
                                      amount_exact, updated_at)
                VALUES (?, ?, '기관', 'CASH', ?, ?, FALSE, ?)
                """, id, name, applyEndAt, alwaysOpen, KstTime.now().toLocalDateTime());
    }
}
