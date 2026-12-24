package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.MyBenefitsQuery;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.notification.NotificationConsentReader;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 내 맞춤 혜택 목록(API-034). 판정 결과(user_policy_match) 기반 목록·정렬·제외. */
@SpringBootTest
@Transactional
class BenefitListTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class AssumeConsent {
        @Bean
        @Primary
        NotificationConsentReader assumeConsent() {
            return NotificationConsentReader.ASSUME_CONSENTED;
        }
    }

    private static final long MEMBER = 71L;

    @Autowired BenefitService benefitService;
    @Autowired PolicyMatchRepository matchRepository;
    @Autowired FavoriteService favoriteService;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;

    @Test
    void orders_by_status_and_lists_only_policies_worth_checking() {
        LocalDate today = KstTime.now().toLocalDate();
        LocalDateTime future = today.plusDays(10).atTime(18, 0);
        LocalDateTime past = today.minusDays(3).atTime(18, 0);
        // 일부러 뒤섞인 순서로 넣는다.
        insertPolicy(5L, future);
        saveMatch(5L, MatchStatus.UPCOMING);
        insertPolicy(1L, future);
        saveMatch(1L, MatchStatus.LIKELY);
        insertPolicy(3L, future);
        saveMatch(3L, MatchStatus.NEEDS_INFO);
        insertPolicy(2L, future);
        saveMatch(2L, MatchStatus.DUPLICATE_CHECK);
        insertPolicy(10L, future);
        saveMatch(10L, MatchStatus.NOTICE_CHECK);
        // 제외 대상
        insertPolicy(4L, future);
        saveMatch(4L, MatchStatus.PARTIAL);
        insertPolicy(6L, past);
        saveMatch(6L, MatchStatus.CLOSED);
        insertPolicy(8L, future);
        saveMatch(8L, MatchStatus.NOT_ELIGIBLE);
        insertPolicy(7L, future);
        saveMatch(7L, MatchStatus.NOT_JUDGED);
        insertPolicy(9L, future);
        saveMatch(9L, null);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, 0, 20);

        assertThat(cards).extracting(PolicyCard::policyId)
                .containsExactly(1L, 2L, 5L, 3L, 10L);
        assertThat(benefitService.count(MEMBER)).isEqualTo(5);
        assertThat(benefitService.count(MEMBER, new MyBenefitsQuery(MatchStatus.NOT_ELIGIBLE, null, null))).isZero();
    }

    /** 조건 일부가 맞지 않거나, 신청이 끝났거나, 조건이 없어 판정하지 못한 정책은 '나에게 맞는 정책'에 섞지 않는다. */
    @ParameterizedTest
    @EnumSource(value = MatchStatus.class, names = {"PARTIAL", "CLOSED", "NOT_JUDGED"})
    void 맞는_정책이라고_하기_어려운_상태는_그_상태를_골랐을_때만_준다(MatchStatus status) {
        insertPolicy(201L, null);
        saveMatch(201L, status);
        insertPolicy(202L, null);
        saveMatch(202L, MatchStatus.NEEDS_INFO);

        MyBenefitsQuery chosen = new MyBenefitsQuery(status, null, null);

        assertThat(benefitService.myBenefits(MEMBER, 0, 20)).extracting(PolicyCard::policyId).containsExactly(202L);
        assertThat(benefitService.count(MEMBER)).isEqualTo(1);
        assertThat(benefitService.myBenefits(MEMBER, chosen, BenefitSort.RECOMMENDED, 0, 20))
                .extracting(PolicyCard::policyId).containsExactly(201L);
        assertThat(benefitService.count(MEMBER, chosen)).isEqualTo(1);
    }

    @Test
    void 정책이_많아도_보여_줄_쪽의_정책만_통째로_읽는다() {
        LocalDateTime future = KstTime.now().toLocalDate().plusDays(10).atTime(18, 0);
        for (long id = 301L; id <= 340L; id++) {
            insertPolicy(id, future);
            saveMatch(id, MatchStatus.LIKELY);
        }
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            assertThat(benefitService.myBenefits(MEMBER, 0, 5)).hasSize(5);
            assertThat(benefitService.count(MEMBER)).isEqualTo(40);

            // 정책 5건과 그 판정 결과 5건
            assertThat(statistics.getEntityLoadCount()).isLessThanOrEqualTo(10);
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test
    void within_same_status_orders_by_deadline_soonest_first() {
        LocalDate today = KstTime.now().toLocalDate();
        insertPolicy(11L, today.plusDays(20).atTime(18, 0));
        saveMatch(11L, MatchStatus.LIKELY);
        insertPolicy(12L, today.plusDays(3).atTime(18, 0));
        saveMatch(12L, MatchStatus.LIKELY);
        insertPolicy(13L, null); // 상시/마감일 없음 → 마감 있는 것 뒤
        saveMatch(13L, MatchStatus.LIKELY);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, 0, 20);

        assertThat(cards).extracting(PolicyCard::policyId)
                .containsExactly(12L, 11L, 13L);
    }

    @Test
    void dday_null_for_closed_and_undated_and_deadline_soon_boundary() {
        LocalDate today = KstTime.now().toLocalDate();
        insertPolicy(21L, today.plusDays(5).atTime(18, 0)); // D-5 → 임박
        saveMatch(21L, MatchStatus.LIKELY);
        insertPolicy(22L, today.plusDays(20).atTime(18, 0)); // D-20 → 임박 아님
        saveMatch(22L, MatchStatus.LIKELY);
        insertPolicy(23L, today.minusDays(1).atTime(18, 0)); // 마감 지남
        saveMatch(23L, MatchStatus.CLOSED);
        insertPolicy(24L, null); // 마감일 없음
        saveMatch(24L, MatchStatus.NEEDS_INFO);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, 0, 20);

        assertThat(card(cards, 21L).dDay()).isEqualTo(5);
        assertThat(card(cards, 21L).deadlineSoon()).isTrue();
        assertThat(card(cards, 22L).dDay()).isEqualTo(20);
        assertThat(card(cards, 22L).deadlineSoon()).isFalse();
        assertThat(card(cards, 24L).dDay()).isNull();
        assertThat(card(closed(), 23L).dDay()).isNull();
    }

    @Test
    void paginates_with_stable_order() {
        LocalDate today = KstTime.now().toLocalDate();
        for (long id = 31L; id <= 35L; id++) {
            insertPolicy(id, today.plusDays(id).atTime(18, 0));
            saveMatch(id, MatchStatus.LIKELY);
        }

        List<PolicyCard> page0 = benefitService.myBenefits(MEMBER, 0, 2);
        List<PolicyCard> page1 = benefitService.myBenefits(MEMBER, 1, 2);

        assertThat(page0).extracting(PolicyCard::policyId).containsExactly(31L, 32L);
        assertThat(page1).extracting(PolicyCard::policyId).containsExactly(33L, 34L);
        assertThat(benefitService.count(MEMBER)).isEqualTo(5);
    }

    @Test
    void reflects_favorite() {
        LocalDate today = KstTime.now().toLocalDate();
        insertPolicy(41L, today.plusDays(10).atTime(18, 0));
        saveMatch(41L, MatchStatus.LIKELY);
        insertPolicy(42L, today.plusDays(10).atTime(18, 0));
        saveMatch(42L, MatchStatus.LIKELY);
        favoriteService.save(MEMBER, 41L);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, 0, 20);

        assertThat(card(cards, 41L).isFavorite()).isTrue();
        assertThat(card(cards, 42L).isFavorite()).isFalse();
    }

    @Test
    void apply_period_end_defaults_to_end_of_day_when_deadline_has_no_time() {
        LocalDate today = KstTime.now().toLocalDate();
        insertPolicy(61L, today.plusDays(10).atStartOfDay()); // 자정 마감 = 시각 없음
        saveMatch(61L, MatchStatus.LIKELY);
        insertPolicy(62L, today.plusDays(10).atTime(18, 0)); // 시각 있음
        saveMatch(62L, MatchStatus.LIKELY);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, 0, 20);

        assertThat(card(cards, 61L).applyPeriod().end().toLocalDate()).isEqualTo(today.plusDays(10));
        assertThat(card(cards, 61L).applyPeriod().end().toLocalTime()).isEqualTo(LocalTime.of(23, 59, 59));
        assertThat(card(cards, 62L).applyPeriod().end().toLocalTime()).isEqualTo(LocalTime.of(18, 0));
    }

    @Test
    void closed_cards_carry_reapply_guide_others_do_not() {
        LocalDate today = KstTime.now().toLocalDate();
        insertPolicy(51L, today.minusDays(2).atTime(18, 0)); // 마감 지남 → CLOSED
        saveMatch(51L, MatchStatus.CLOSED);
        insertPolicy(52L, today.plusDays(10).atTime(18, 0));
        saveMatch(52L, MatchStatus.LIKELY);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, 0, 20);

        assertThat(card(cards, 52L).reapplyGuide()).isNull();
        assertThat(card(closed(), 51L).reapplyGuide()).isNotNull();
    }

    @Test
    void filters_by_status() {
        LocalDate today = KstTime.now().toLocalDate();
        LocalDateTime future = today.plusDays(10).atTime(18, 0);
        insertPolicy(81L, future);
        saveMatch(81L, MatchStatus.LIKELY);
        insertPolicy(82L, future);
        saveMatch(82L, MatchStatus.NEEDS_INFO);
        insertPolicy(83L, future);
        saveMatch(83L, MatchStatus.LIKELY);

        MyBenefitsQuery query = new MyBenefitsQuery(MatchStatus.LIKELY, null, null);
        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, query, BenefitSort.RECOMMENDED, 0, 20);

        assertThat(cards).extracting(PolicyCard::policyId).containsExactly(81L, 83L);
        assertThat(benefitService.count(MEMBER, query)).isEqualTo(2);
    }

    @Test
    void filters_by_policy_type() {
        LocalDate today = KstTime.now().toLocalDate();
        LocalDateTime future = today.plusDays(10).atTime(18, 0);
        insertPolicy(91L, future, PolicyType.CASH, future);
        saveMatch(91L, MatchStatus.LIKELY);
        insertPolicy(92L, future, PolicyType.LOAN, future);
        saveMatch(92L, MatchStatus.LIKELY);

        MyBenefitsQuery query = new MyBenefitsQuery(null, PolicyType.CASH, null);
        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, query, BenefitSort.RECOMMENDED, 0, 20);

        assertThat(cards).extracting(PolicyCard::policyId).containsExactly(91L);
    }

    @Test
    void 정책의_분야를_카드에_담고_분야로_거른다() {
        LocalDateTime future = KstTime.now().toLocalDate().plusDays(10).atTime(18, 0);
        insertPolicy(101L, future);
        jdbcTemplate.update("UPDATE policies SET category = 'HOUSING' WHERE id = 101");
        saveMatch(101L, MatchStatus.LIKELY);
        insertPolicy(102L, future); // 분야를 정하지 못한 정책
        saveMatch(102L, MatchStatus.LIKELY);

        MyBenefitsQuery housing = new MyBenefitsQuery(null, null, Category.HOUSING);
        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, housing, BenefitSort.RECOMMENDED, 0, 20);

        assertThat(cards).extracting(PolicyCard::policyId).containsExactly(101L);
        assertThat(cards.get(0).category()).isEqualTo(Category.HOUSING);
        assertThat(benefitService.count(MEMBER, housing)).isEqualTo(1);
        assertThat(benefitService.count(MEMBER)).isEqualTo(2);
    }

    @Test
    void sort_by_deadline_ignores_status_order() {
        LocalDate today = KstTime.now().toLocalDate();
        insertPolicy(111L, today.plusDays(20).atTime(18, 0));
        saveMatch(111L, MatchStatus.LIKELY);
        insertPolicy(112L, today.plusDays(3).atTime(18, 0));
        saveMatch(112L, MatchStatus.NOTICE_CHECK); // 낮은 상태지만 마감 더 빠름
        insertPolicy(113L, null); // 마감일 없음 → 뒤로
        saveMatch(113L, MatchStatus.LIKELY);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, MyBenefitsQuery.all(), BenefitSort.DEADLINE, 0, 20);

        assertThat(cards).extracting(PolicyCard::policyId).containsExactly(112L, 111L, 113L);
    }

    @Test
    void sort_by_latest_orders_by_created_at_desc() {
        LocalDate today = KstTime.now().toLocalDate();
        LocalDateTime future = today.plusDays(10).atTime(18, 0);
        insertPolicy(121L, future, PolicyType.CASH, today.minusDays(5).atStartOfDay());
        saveMatch(121L, MatchStatus.LIKELY);
        insertPolicy(122L, future, PolicyType.CASH, today.minusDays(1).atStartOfDay());
        saveMatch(122L, MatchStatus.LIKELY);
        insertPolicy(123L, future, PolicyType.CASH, today.minusDays(3).atStartOfDay());
        saveMatch(123L, MatchStatus.LIKELY);

        List<PolicyCard> cards = benefitService.myBenefits(MEMBER, MyBenefitsQuery.all(), BenefitSort.LATEST, 0, 20);

        assertThat(cards).extracting(PolicyCard::policyId).containsExactly(122L, 123L, 121L);
    }

    private List<PolicyCard> closed() {
        return benefitService.myBenefits(MEMBER, new MyBenefitsQuery(MatchStatus.CLOSED, null, null),
                BenefitSort.RECOMMENDED, 0, 20);
    }

    private static PolicyCard card(List<PolicyCard> cards, long id) {
        return cards.stream().filter(c -> c.policyId() == id).findFirst().orElseThrow();
    }

    private void saveMatch(long policyId, MatchStatus status) {
        matchRepository.save(PolicyMatch.of(MEMBER, policyId, status, null, List.of(), 1, false,
                KstTime.now().toLocalDateTime()));
    }

    private void insertPolicy(long id, LocalDateTime applyEndAt) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_end_at, apply_always_open, amount_exact, updated_at)
                VALUES (?, ?, ?, FALSE, FALSE, ?)
                """, id, "정책" + id, applyEndAt, KstTime.now().toLocalDateTime());
    }

    private void insertPolicy(long id, LocalDateTime applyEndAt, PolicyType policyType, LocalDateTime createdAt) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_end_at, apply_always_open, amount_exact, policy_type, created_at, updated_at)
                VALUES (?, ?, ?, FALSE, FALSE, ?, ?, ?)
                """, id, "정책" + id, applyEndAt, policyType.name(), createdAt, KstTime.now().toLocalDateTime());
    }
}
