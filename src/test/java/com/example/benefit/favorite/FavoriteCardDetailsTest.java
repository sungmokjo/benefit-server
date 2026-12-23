package com.example.benefit.favorite;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.favorite.dto.FavoriteItem;
import com.example.benefit.notification.NotificationConsentReader;
import com.example.benefit.onboarding.OnboardingStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 관심 정책 카드의 분류·출처·대상 지역 밖 표시·마감 재신청 안내. */
@SpringBootTest
@Transactional
class FavoriteCardDetailsTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class AssumeConsent {
        @Bean
        @Primary
        NotificationConsentReader assumeConsent() {
            return NotificationConsentReader.ASSUME_CONSENTED;
        }
    }

    @Autowired FavoriteService favoriteService;
    @Autowired MemberRepository memberRepository;
    @Autowired OnboardingStore onboardingStore;
    @Autowired JdbcTemplate jdbcTemplate;

    Long memberId;

    @BeforeEach
    void setUp() {
        memberId = memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, "kakao-fc", null, "다원",
                YearMonth.of(2004, 3), Instant.now())).getId();
        // 서울 마포구에 산다
        onboardingStore.saveStep(memberId, OnboardingStep.BASIC, Map.of("regionCode", "11440"));
    }

    @Test
    void card_has_category_source_and_region_flag() {
        LocalDateTime later = KstTime.now().toLocalDateTime().plusDays(30);
        insertPolicy(1L, later, "HOUSING", "GOV24", LocalDateTime.of(2026, 12, 3, 10, 0), "11");      // 서울 전역
        insertPolicy(2L, later, "EMPLOYMENT", null, null, "26");                                       // 부산
        insertPolicy(3L, later, null, "YOUTH_CENTER", null, null);                                     // 전국
        insertPolicy(4L, KstTime.now().toLocalDateTime().minusDays(1), null, null, null, "11440");     // 마감·마포구
        for (long id = 1; id <= 4; id++) {
            favoriteService.save(memberId, id);
        }

        List<FavoriteItem> items = favoriteService.list(memberId, FavoriteSort.DEADLINE, 0, 20).list().items();

        FavoriteItem seoul = item(items, 1L);
        assertThat(seoul.card().category()).isEqualTo(Category.HOUSING);
        assertThat(seoul.card().source().source()).isEqualTo("GOV24");
        assertThat(seoul.card().source().sourceName()).isEqualTo("정부24 공공서비스(혜택) 정보");
        assertThat(seoul.card().source().sourceModifiedAt()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(seoul.outOfRegion()).isFalse();
        assertThat(seoul.card().reapplyGuide()).isNull();

        assertThat(item(items, 2L).outOfRegion()).isTrue();
        assertThat(item(items, 2L).card().source()).isNull();
        assertThat(item(items, 3L).outOfRegion()).isFalse();
        assertThat(item(items, 3L).card().source().sourceModifiedAt()).isNull();
        assertThat(item(items, 4L).outOfRegion()).isFalse();
        assertThat(item(items, 4L).card().reapplyGuide()).isNotNull();
    }

    @Test
    void region_rules() {
        assertThat(FavoriteServiceImpl.outOfRegion("11", "11440")).isFalse();
        assertThat(FavoriteServiceImpl.outOfRegion("11440", "11440")).isFalse();
        assertThat(FavoriteServiceImpl.outOfRegion("26", "11440")).isTrue();
        assertThat(FavoriteServiceImpl.outOfRegion("11410", "11440")).isTrue();
        assertThat(FavoriteServiceImpl.outOfRegion(null, "11440")).isFalse();
        assertThat(FavoriteServiceImpl.outOfRegion("11", null)).isFalse();
    }

    @Test
    void region_rules_know_former_codes_and_cities_with_districts() {
        // 광주·전남은 전남광주통합특별시(12)가 됐다. 예전에 저장한 거주지(29·46)와도 이어져야 한다.
        assertThat(FavoriteServiceImpl.outOfRegion("12", "29170")).isFalse();    // 광주 북구
        assertThat(FavoriteServiceImpl.outOfRegion("12300", "29170")).isFalse(); // 광주 북구 = 12300
        assertThat(FavoriteServiceImpl.outOfRegion("12110", "29170")).isTrue();  // 목포시
        // 구가 있는 시
        assertThat(FavoriteServiceImpl.outOfRegion("41110", "41111")).isFalse(); // 수원시 정책, 장안구 주민
        assertThat(FavoriteServiceImpl.outOfRegion("41111", "41110")).isFalse(); // 장안구 정책인데 수원시까지만 입력 → 모름
        assertThat(FavoriteServiceImpl.outOfRegion("41111", "41113")).isTrue();  // 장안구 정책, 권선구 주민
        // 시·도까지만 알면 시·군·구 정책이 맞는지 알 수 없다
        assertThat(FavoriteServiceImpl.outOfRegion("11440", "11")).isFalse();
        assertThat(FavoriteServiceImpl.outOfRegion("11440", "26")).isTrue();
    }

    @Test
    void region_flag_looks_at_every_target_area() {
        LocalDateTime later = KstTime.now().toLocalDateTime().plusDays(30);
        insertPolicy(1L, later, null, null, null, "11");  // 서울 안 두 구만 대상
        insertPolicy(2L, later, null, null, null, "11");
        insertPolicy(3L, later, null, null, null, null);  // 여러 시·도만 대상
        jdbcTemplate.update("UPDATE policies SET region_codes = '11110,11680' WHERE id = 1"); // 종로구·강남구
        jdbcTemplate.update("UPDATE policies SET region_codes = '11110,11440' WHERE id = 2"); // 종로구·마포구
        jdbcTemplate.update("UPDATE policies SET region_codes = '27,47' WHERE id = 3");       // 대구·경북
        for (long id = 1; id <= 3; id++) {
            favoriteService.save(memberId, id);
        }

        List<FavoriteItem> items = favoriteService.list(memberId, FavoriteSort.DEADLINE, 0, 20).list().items();

        assertThat(item(items, 1L).outOfRegion()).isTrue();
        assertThat(item(items, 2L).outOfRegion()).isFalse();
        assertThat(item(items, 3L).outOfRegion()).isTrue();
    }

    private static FavoriteItem item(List<FavoriteItem> items, long policyId) {
        return items.stream().filter(i -> i.card().policyId() == policyId).findFirst().orElseThrow();
    }

    private void insertPolicy(long id, LocalDateTime end, String category, String source, LocalDateTime sourceModifiedAt,
                              String regionCode) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_end_at, apply_always_open, amount_exact, category, source,
                                      source_modified_at, region_code, created_at, updated_at)
                VALUES (?, ?, ?, FALSE, FALSE, ?, ?, ?, ?, ?, ?)
                """, id, "정책" + id, end, category, source, sourceModifiedAt, regionCode,
                KstTime.now().toLocalDateTime(), KstTime.now().toLocalDateTime());
    }
}
