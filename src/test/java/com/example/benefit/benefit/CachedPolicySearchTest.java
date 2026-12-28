package com.example.benefit.benefit;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.segment.repository.SegmentCategoryRepository;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.favorite.MatchSummaries;
import com.example.benefit.support.ApiTestSupport;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 검색이 메모리의 목록을 쓸 때(운영과 같은 설정)의 결과. */
class CachedPolicySearchTest extends ApiTestSupport {

    @Autowired PolicyRepository policyRepository;
    @Autowired FavoriteService favoriteService;
    @Autowired MatchSummaries matchSummaries;
    @Autowired SegmentCategoryRepository segmentCategoryRepository;

    private PolicyService policyService;

    @BeforeEach
    void setUp() {
        insert(1L, "청년 월세 지원", "월세를 지원해요");
        insert(2L, "LH 전세임대", "보증금의 100%를 빌려줘요");
        insert(3L, "국가장학금", "등록금을 지원해요");
        PolicySearchIndex index = new PolicySearchIndex(policyRepository, task -> { }, Clock.systemUTC(), Duration.ofHours(1));
        index.afterSingletonsInstantiated();
        policyService = new PolicyService(policyRepository, index, favoriteService, matchSummaries, segmentCategoryRepository);
    }

    @Test
    void card_shows_the_stored_policy_not_the_remembered_one() {
        jdbcClient.sql("UPDATE policies SET name = '청년 월세 특별지원', amount_text = '월 20만원' WHERE id = 1").update();

        PolicyCard card = search("월세").getFirst();

        assertThat(card.name()).isEqualTo("청년 월세 특별지원");
        assertThat(card.amountText()).isEqualTo("월 20만원");
    }

    @Test
    void policy_deleted_after_reading_the_list_is_left_out() {
        jdbcClient.sql("DELETE FROM policies WHERE id = 1").update();

        assertThat(search(null)).extracting(PolicyCard::policyId).containsExactly(3L, 2L);
    }

    @Test
    void keyword_ignores_case_and_full_width_letters() {
        assertThat(search("lh")).extracting(PolicyCard::policyId).containsExactly(2L);
        assertThat(search("ＬＨ　전세")).extracting(PolicyCard::policyId).containsExactly(2L);
    }

    @Test
    void wildcards_are_plain_letters() {
        assertThat(search("100%")).extracting(PolicyCard::policyId).containsExactly(2L);
        assertThat(search("%")).extracting(PolicyCard::policyId).containsExactly(2L);
        assertThat(search("_")).isEmpty();
    }

    @Test
    void keyword_does_not_match_across_two_fields() {
        // 이름의 끝과 지원 내용의 처음을 이은 말로는 찾지 않는다
        assertThat(search("국가장학금등록금")).isEmpty();
    }

    private List<PolicyCard> search(String keyword) {
        PolicySearchQuery query = new PolicySearchQuery(keyword, null, null, null, null);
        List<PolicyCard> cards = policyService.search(query, null, PolicySort.LATEST, 0, 20);
        return cards;
    }

    private void insert(long id, String name, String content) {
        jdbcClient.sql("""
                        INSERT INTO policies (id, name, support_content, apply_always_open, amount_exact, created_at, updated_at)
                        VALUES (?, ?, ?, TRUE, FALSE, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')
                        """)
                .params(id, name, content).update();
    }
}
