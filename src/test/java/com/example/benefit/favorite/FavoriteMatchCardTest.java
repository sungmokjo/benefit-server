package com.example.benefit.favorite;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.favorite.dto.FavoriteItem;
import com.example.benefit.notification.NotificationConsentReader;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 관심 정책 카드의 판정 결과(status·statusLabel·primaryReason). */
@SpringBootTest
@Transactional
class FavoriteMatchCardTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class AssumeConsent {
        @Bean
        @Primary
        NotificationConsentReader assumeConsent() {
            return NotificationConsentReader.ASSUME_CONSENTED;
        }
    }

    private static final long MEMBER = 51L;

    @Autowired FavoriteService favoriteService;
    @Autowired PolicyMatchRepository matchRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired JsonMapper jsonMapper;

    private static final EligibilityReason PASS = reason(RuleResult.PASS, "[충족] 거주지: 서울 마포구");
    private static final EligibilityReason FAIL = reason(RuleResult.FAIL, "[미충족] 나이: 만 35세 — 기준 '만 19~34세'");
    private static final EligibilityReason UNKNOWN = unknown(UnknownReason.U1_NO_USER_VALUE, "householdMonthlyIncome",
            "[확인 필요] 소득: 입력 안 함");
    /** '모름'으로 답해 지금은 묻지 않는 조건. */
    private static final EligibilityReason NOT_ASKED = unknown(UnknownReason.U1_NO_USER_VALUE, null, "[확인 필요] 학력: 모름");
    private static final EligibilityReason NOTICE_ONLY = unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null,
            "[확인 필요] 성적: 공고에서 확인해 주세요");

    @Test
    void card_shows_judgment_or_stays_empty() {
        insertPolicy(1L);
        insertPolicy(2L);
        insertPolicy(3L);
        favoriteService.save(MEMBER, 1L);
        favoriteService.save(MEMBER, 2L);
        favoriteService.save(MEMBER, 3L);
        saveMatch(1L, MatchStatus.LIKELY, List.of(UNKNOWN, PASS));
        saveMatch(2L, MatchStatus.PARTIAL, List.of(PASS, FAIL));

        List<FavoriteItem> items = favoriteService.list(MEMBER, FavoriteSort.DEADLINE, 0, 20).list().items();

        FavoriteItem likely = item(items, 1L);
        assertThat(likely.card().status()).isEqualTo(MatchStatus.LIKELY);
        assertThat(likely.card().statusLabel()).isEqualTo("신청 가능성 높음");
        assertThat(likely.card().primaryReason()).isEqualTo(PASS.sentence());
        assertThat(item(items, 2L).card().primaryReason()).isEqualTo(FAIL.sentence());
        assertThat(item(items, 3L).card().status()).isNull();
        assertThat(item(items, 3L).card().primaryReason()).isNull();
    }

    @Test
    void primary_reason_rules() {
        assertThat(MatchSummaries.primaryReason(MatchStatus.NEEDS_INFO, List.of(PASS, UNKNOWN))).isEqualTo(UNKNOWN.sentence());
        assertThat(MatchSummaries.primaryReason(MatchStatus.LIKELY, List.of(UNKNOWN))).isEqualTo(UNKNOWN.sentence());
        assertThat(MatchSummaries.primaryReason(MatchStatus.CLOSED, List.of(FAIL, PASS))).isEqualTo(FAIL.sentence());
        assertThat(MatchSummaries.primaryReason(MatchStatus.LIKELY, List.of())).isNull();
        // '정보 더 입력하기' 버튼 옆에는 회원에게 물을 조건을, 공고를 봐야 하는 정책에는 그 조건을 쓴다
        assertThat(MatchSummaries.primaryReason(MatchStatus.NEEDS_INFO, List.of(NOTICE_ONLY, NOT_ASKED, UNKNOWN)))
                .isEqualTo(UNKNOWN.sentence());
        assertThat(MatchSummaries.primaryReason(MatchStatus.NEEDS_INFO, List.of(PASS, NOTICE_ONLY))).isEqualTo(NOTICE_ONLY.sentence());
        assertThat(MatchSummaries.primaryReason(MatchStatus.NOTICE_CHECK, List.of(PASS, NOT_ASKED, NOTICE_ONLY)))
                .isEqualTo(NOTICE_ONLY.sentence());
        assertThat(MatchSummaries.primaryReason(MatchStatus.NOTICE_CHECK, List.of(PASS, NOT_ASKED))).isEqualTo(NOT_ASKED.sentence());
    }

    private static EligibilityReason reason(RuleResult result, String sentence) {
        return new EligibilityReason("조건", ConditionType.CORE, result, null, null, null, sentence, null, null, null);
    }

    private static EligibilityReason unknown(UnknownReason unknownReason, String missingField, String sentence) {
        return new EligibilityReason("조건", ConditionType.EXTRA, RuleResult.UNKNOWN, unknownReason, null, null, sentence,
                null, null, missingField);
    }

    private void saveMatch(long policyId, MatchStatus status, List<EligibilityReason> reasons) {
        matchRepository.save(PolicyMatch.of(MEMBER, policyId, status, jsonMapper.writeValueAsString(reasons), List.of(), 1,
                false, KstTime.now().toLocalDateTime()));
    }

    private static FavoriteItem item(List<FavoriteItem> items, long policyId) {
        return items.stream().filter(i -> i.card().policyId() == policyId).findFirst().orElseThrow();
    }

    private void insertPolicy(long id) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_end_at, apply_always_open, amount_exact, updated_at)
                VALUES (?, ?, ?, FALSE, FALSE, ?)
                """, id, "정책" + id, KstTime.now().toLocalDateTime().plusDays(30 + id), KstTime.now().toLocalDateTime());
    }
}
