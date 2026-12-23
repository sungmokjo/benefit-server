package com.example.benefit;

import com.example.benefit.benefit.PolicyService;
import com.example.benefit.benefit.PolicySort;
import com.example.benefit.benefit.dto.PolicyDetailResponse;
import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 전체 정책 검색(API-036, BEN-03) 검증.
 * <p>정책은 수집(DAT-01)이 채우는 읽기 전용 데이터라 테스트 데이터는 SQL로 넣는다.
 */
@SpringBootTest
@Transactional
class PolicySearchTest {

    @Autowired PolicyService policyService;
    @Autowired JdbcTemplate jdbcTemplate;

    private static final PolicySearchQuery ALL =
            new PolicySearchQuery(null, null, null, null, null);

    @Test
    void keyword_ignores_spaces_and_matches_name_org_and_content() {
        // 이름에 '청년월세'(붙여 씀)
        insert(10L, "청년월세 특별지원", "국토교통부", "CASH", "월세 지원");
        // 기관명으로 매칭(청년월세지원센터)
        insert(11L, "주거급여", "청년월세지원센터", "SERVICE", "임대료 보조");
        // 내용(support_content)으로 매칭
        insert(12L, "사회초년생 지원", "고용노동부", "CASH", "청년 월세 보조금");
        // 매칭 안 되는 것
        insert(13L, "국가장학금", "한국장학재단", "SCHOLARSHIP", "등록금 지원");

        List<PolicyCard> result =
                policyService.search(withKeyword("청년 월세"), null, PolicySort.LATEST, 0, 20);

        assertThat(result).extracting(PolicyCard::policyId)
                .containsExactlyInAnyOrder(10L, 11L, 12L);
        assertThat(policyService.countSearch(withKeyword("청년 월세"))).isEqualTo(3);
    }

    @Test
    void latest_sort_is_by_created_at_desc() {
        insertAt(20L, "A", LocalDateTime.of(2026, 1, 1, 0, 0));
        insertAt(21L, "B", LocalDateTime.of(2026, 6, 1, 0, 0));
        insertAt(22L, "C", LocalDateTime.of(2026, 3, 1, 0, 0));

        List<PolicyCard> result = policyService.search(ALL, null, PolicySort.LATEST, 0, 20);

        assertThat(result).extracting(PolicyCard::policyId)
                .containsExactly(21L, 22L, 20L);
    }

    @Test
    void deadline_sort_puts_open_soonest_first_then_undated_then_closed() {
        LocalDate today = LocalDate.now();
        insertDeadline(30L, "곧 마감", today.plusDays(3).atTime(18, 0), false); // 열림, D-3
        insertDeadline(31L, "여유 마감", today.plusDays(30).atTime(18, 0), false); // 열림, D-30
        insertDeadline(32L, "상시", null, true); // 상시
        insertDeadline(33L, "이미 마감", today.minusDays(5).atTime(18, 0), false); // 마감 지남

        List<PolicyCard> result = policyService.search(ALL, null, PolicySort.DEADLINE, 0, 20);

        assertThat(result).extracting(PolicyCard::policyId)
                .containsExactly(30L, 31L, 32L, 33L);
    }

    @Test
    void dday_is_null_for_not_started_future_end_counts_down_and_closed_is_null() {
        LocalDate today = LocalDate.now();
        // 아직 시작 전이지만 마감일이 미래 → dDay는 마감까지 남은 일수(시작 전 여부는 구분하지 않음)
        insertPeriod(40L, "시작 전", today.plusDays(2).atTime(9, 0), today.plusDays(10).atTime(18, 0), false);
        insertDeadline(41L, "마감 지남", today.minusDays(1).atTime(18, 0), false);
        insertDeadline(42L, "상시", null, true);

        List<PolicyCard> cards = policyService.search(ALL, null, PolicySort.LATEST, 0, 20);

        assertThat(card(cards, 40L).dDay()).isEqualTo(10);
        assertThat(card(cards, 40L).deadlineSoon()).isFalse();
        assertThat(card(cards, 41L).dDay()).isNull();  // 마감 지난 정책도 목록에는 포함
        assertThat(card(cards, 42L).dDay()).isNull();  // 상시
    }

    @Test
    void filters_by_policy_type() {
        insert(50L, "현금 지원", "기관", "CASH", "내용");
        insert(51L, "장학금", "기관", "SCHOLARSHIP", "내용");

        PolicySearchQuery onlyCash =
                new PolicySearchQuery(null, null, PolicyType.CASH, null, null);

        assertThat(policyService.search(onlyCash, null, PolicySort.LATEST, 0, 20))
                .extracting(PolicyCard::policyId).containsExactly(50L);
    }

    @Test
    void unsupported_filter_returns_empty_until_columns_exist() {
        // category·region·segment는 아직 거를 수 없으므로, 오면 전체가 아니라 빈 결과·0을 준다
        // (안 그러면 홈 분야 카드가 모두 같은 전체 정책 수를 보여 준다).
        insert(70L, "현금 지원", "기관", "CASH", "내용");

        PolicySearchQuery byCategory =
                new PolicySearchQuery(null, Category.HOUSING, null, null, null);
        assertThat(policyService.search(byCategory, null, PolicySort.LATEST, 0, 20)).isEmpty();
        assertThat(policyService.countSearch(byCategory)).isZero();

        PolicySearchQuery bySegment =
                new PolicySearchQuery(null, null, null, null, Segment.YOUTH);
        assertThat(policyService.search(bySegment, null, PolicySort.LATEST, 0, 20)).isEmpty();
        assertThat(policyService.countSearch(bySegment)).isZero();

        PolicySearchQuery byRegion =
                new PolicySearchQuery(null, null, null, "11", null);
        assertThat(policyService.search(byRegion, null, PolicySort.LATEST, 0, 20)).isEmpty();
        assertThat(policyService.countSearch(byRegion)).isZero();
    }

    @Test
    void detail_of_missing_policy_is_404_policy_not_found() {
        assertThatThrownBy(() -> policyService.getDetail(9999L, null))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.POLICY_NOT_FOUND));
    }

    @Test
    void detail_of_existing_policy_returns_card_with_name() {
        insert(60L, "청년월세 특별지원", "국토교통부", "CASH", "월세 지원");

        PolicyDetailResponse detail = policyService.getDetail(60L, null);

        assertThat(detail.card().policyId()).isEqualTo(60L);
        assertThat(detail.card().name()).isEqualTo("청년월세 특별지원");
        assertThat(detail.card().organization()).isEqualTo("국토교통부");
        assertThat(detail.disclaimer()).isNotBlank();
    }

    private static PolicySearchQuery withKeyword(String keyword) {
        return new PolicySearchQuery(keyword, null, null, null, null);
    }

    private static PolicyCard card(List<PolicyCard> cards, long id) {
        return cards.stream().filter(c -> c.policyId() == id).findFirst().orElseThrow();
    }

    private void insert(long id, String name, String org, String type, String content) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, organization, policy_type, apply_always_open,
                                      support_content, amount_exact, created_at, updated_at)
                VALUES (?, ?, ?, ?, TRUE, ?, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, name, org, type, content);
    }

    private void insertAt(long id, String name, LocalDateTime createdAt) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_always_open, amount_exact, created_at, updated_at)
                VALUES (?, ?, TRUE, FALSE, ?, ?)
                """, id, name, createdAt, createdAt);
    }

    private void insertDeadline(long id, String name, LocalDateTime end, boolean alwaysOpen) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_end_at, apply_always_open, amount_exact,
                                      created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, name, end, alwaysOpen);
    }

    private void insertPeriod(long id, String name, LocalDateTime start, LocalDateTime end, boolean alwaysOpen) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_start_at, apply_end_at, apply_always_open, amount_exact,
                                      created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, name, start, end, alwaysOpen);
    }
}
