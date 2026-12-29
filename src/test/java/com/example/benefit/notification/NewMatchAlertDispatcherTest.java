package com.example.benefit.notification;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.notification.dto.NotificationItem;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 새 맞춤 정책 알림: 첫 판정 결과는 알리지 않음, INSTANT·DAILY·WEEKLY 묶음, OFF·분류 꺼짐은 본 것으로만 기록.
 */
@SpringBootTest
@Transactional
class NewMatchAlertDispatcherTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class AssumeConsent {
        @Bean
        @Primary
        NotificationConsentReader assumeConsent() {
            return NotificationConsentReader.ASSUME_CONSENTED;
        }
    }

    private static final long MEMBER = 61L;
    private static final OffsetDateTime TUE_11 = OffsetDateTime.of(2026, 12, 22, 11, 0, 0, 0, ZoneOffset.ofHours(9));

    @Autowired NewMatchAlertDispatcher dispatcher;
    @Autowired NotificationService notificationService;
    @Autowired NotificationSettingService settingService;
    @Autowired PolicyMatchRepository matchRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void first_judgment_is_baseline_then_instant_alerts_each_new_policy_once() {
        setDigest(NewPolicyDigest.INSTANT, true);
        match(1L, MatchStatus.LIKELY);
        match(2L, MatchStatus.NEEDS_INFO);

        assertThat(dispatcher.dispatch(TUE_11)).isZero();

        match(3L, MatchStatus.LIKELY);
        match(2L, MatchStatus.LIKELY);
        assertThat(dispatcher.dispatch(TUE_11)).isEqualTo(2);
        assertThat(dispatcher.dispatch(TUE_11.plusHours(1))).isZero();
        assertThat(inbox()).extracting(NotificationItem::title).containsOnly("새 맞춤 정책이 있어요");
        assertThat(inbox()).hasSize(2);
    }

    @Test
    void hidden_duplicate_is_never_alerted_even_after_it_becomes_the_shown_one() {
        setDigest(NewPolicyDigest.INSTANT, true);
        match(1L, MatchStatus.LIKELY);
        dispatcher.dispatch(TUE_11);

        match(2L, MatchStatus.LIKELY);
        match(3L, MatchStatus.LIKELY);
        jdbcTemplate.update("UPDATE policies SET duplicate_of = 2 WHERE id = 3");
        assertThat(dispatcher.dispatch(TUE_11)).isEqualTo(1);
        assertThat(inbox()).singleElement().satisfies(n -> assertThat(n.body()).contains("정책2"));

        jdbcTemplate.update("UPDATE policies SET duplicate_of = NULL WHERE id = 3");
        jdbcTemplate.update("UPDATE policies SET duplicate_of = 3 WHERE id = 2");
        assertThat(dispatcher.dispatch(TUE_11.plusHours(1))).isZero();
    }

    @Test
    void many_new_policies_at_once_become_one_alert_even_when_instant() {
        setDigest(NewPolicyDigest.INSTANT, true);
        match(1L, MatchStatus.LIKELY);
        dispatcher.dispatch(TUE_11);

        for (long policyId = 2; policyId <= 7; policyId++) {
            match(policyId, MatchStatus.LIKELY);
        }
        assertThat(dispatcher.dispatch(TUE_11)).isEqualTo(1);
        assertThat(inbox()).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("새 맞춤 정책 6개");
            assertThat(n.body()).contains("정책2", "외 5개");
        });
        assertThat(dispatcher.dispatch(TUE_11.plusHours(1))).isZero();

        // 같은 날 또 몰려도 새 정책은 놓치지 않고 한 번 더 묶어 알린다
        for (long policyId = 8; policyId <= 13; policyId++) {
            match(policyId, MatchStatus.LIKELY);
        }
        assertThat(dispatcher.dispatch(TUE_11.plusHours(2))).isEqualTo(1);
        assertThat(inbox()).hasSize(2);
    }

    @Test
    void daily_digest_bundles_once_per_day() {
        setDigest(NewPolicyDigest.DAILY, true);
        match(1L, MatchStatus.LIKELY);
        dispatcher.dispatch(TUE_11);

        match(2L, MatchStatus.LIKELY);
        match(3L, MatchStatus.LIKELY);
        assertThat(dispatcher.dispatch(TUE_11)).isEqualTo(1);
        assertThat(inbox()).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("새 맞춤 정책 2개");
            assertThat(n.body()).contains("정책2", "외 1개");
        });

        match(4L, MatchStatus.LIKELY);
        assertThat(dispatcher.dispatch(TUE_11.plusHours(3))).isZero();
        assertThat(dispatcher.dispatch(TUE_11.plusDays(1))).isEqualTo(1);
        assertThat(inbox()).hasSize(2);
    }

    @Test
    void off_or_category_off_marks_seen_without_alert() {
        setDigest(NewPolicyDigest.OFF, true);
        match(1L, MatchStatus.LIKELY);
        dispatcher.dispatch(TUE_11);
        match(2L, MatchStatus.LIKELY);
        assertThat(dispatcher.dispatch(TUE_11)).isZero();

        setDigest(NewPolicyDigest.INSTANT, false);
        match(3L, MatchStatus.LIKELY);
        assertThat(dispatcher.dispatch(TUE_11)).isZero();

        // 다시 켜도 이미 본 정책은 보내지 않는다
        setDigest(NewPolicyDigest.INSTANT, true);
        assertThat(dispatcher.dispatch(TUE_11)).isZero();
        assertThat(inbox()).isEmpty();
    }

    @Test
    void weekly_digest_only_on_monday() {
        assertThat(NewMatchAlertDispatcher.digestKey(NewPolicyDigest.WEEKLY, LocalDate.of(2026, 12, 22))).isNull();
        assertThat(NewMatchAlertDispatcher.digestKey(NewPolicyDigest.WEEKLY, LocalDate.of(2026, 12, 21)))
                .isEqualTo("NEW_MATCH_DIGEST:W2026-52");
        assertThat(NewMatchAlertDispatcher.digestKey(NewPolicyDigest.DAILY, LocalDate.of(2026, 12, 22)))
                .isEqualTo("NEW_MATCH_DIGEST:2026-12-22");
    }

    private List<NotificationItem> inbox() {
        return notificationService.inbox(MEMBER, NotificationType.NEW_MATCH, false, 0, 20).inbox().items();
    }

    private void setDigest(NewPolicyDigest digest, boolean newMatchCategory) {
        settingService.update(MEMBER, new NotificationSettingsUpdateRequest(
                new NotificationSettingsUpdateRequest.DeadlineAlerts(true, List.of(7, 3, 1)), true, digest,
                new NotificationSettingsUpdateRequest.Categories(true, true, newMatchCategory, true, true)));
    }

    private void match(long policyId, MatchStatus status) {
        if (jdbcTemplate.queryForObject("SELECT COUNT(*) FROM policies WHERE id = ?", Integer.class, policyId) == 0) {
            jdbcTemplate.update("""
                    INSERT INTO policies (id, name, apply_always_open, amount_exact, updated_at)
                    VALUES (?, ?, TRUE, FALSE, ?)
                    """, policyId, "정책" + policyId, KstTime.now().toLocalDateTime());
        }
        matchRepository.save(PolicyMatch.of(MEMBER, policyId, status, "[]", List.of(), 1, false,
                KstTime.now().toLocalDateTime()));
    }
}
