package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.benefit.BenefitService;
import com.example.benefit.benefit.MissedBenefitService;
import com.example.benefit.benefit.BenefitSort;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;

/** 같은 정책을 묶은 뒤 목록·개수에는 대표만 나오고, 나머지도 링크로는 열리는지 본다. */
class PolicyDuplicateMarkerTest extends ApiTestSupport {

    private static final long MEMBER = 71L;
    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 1, 3, 0);

    @Autowired
    private PolicyDuplicateMarker marker;
    @Autowired
    private PolicyMatchRepository matches;
    @Autowired
    private BenefitService benefitService;
    @Autowired
    private MissedBenefitService missedBenefitService;

    private long shown;
    private long hidden;

    @BeforeEach
    void insertPolicies() {
        shown = insert("GOV24", "정선군 출생아 양육비 지원");
        hidden = insert("BOKJIRO_LOCAL", "정선군 출생아 양육비 지원사업");
    }

    @Test
    void 대표_정책을_적고_내용_변경_시각은_그대로_두며_다시_불러도_쓰지_않는다() {
        assertThat(marker.mark()).isEqualTo(1);

        assertThat(duplicateOf(hidden)).isEqualTo(shown);
        assertThat(duplicateOf(shown)).isNull();
        assertThat(jdbcClient.sql("SELECT updated_at FROM policies WHERE id = :id").param("id", hidden)
                .query(LocalDateTime.class).single()).isEqualTo(UPDATED_AT);
        assertThat(marker.mark()).isZero();
    }

    @Test
    void 이름이_바뀌어_더는_같은_정책이_아니면_다시_따로_보인다() {
        marker.mark();
        jdbcClient.sql("UPDATE policies SET name = '정선군 난임 지원' WHERE id = :id").param("id", hidden).update();

        assertThat(marker.mark()).isEqualTo(1);
        assertThat(duplicateOf(hidden)).isNull();
    }

    @Test
    void 검색에는_대표만_나오고_숨은_정책의_이름으로도_대표를_찾으며_상세는_둘_다_열린다() throws Exception {
        marker.mark();

        mockMvc.perform(get("/api/v1/policies").param("keyword", "양육비 지원사업"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(1))
                .andExpect(jsonPath("$.data[0].policyId").value(shown));
        mockMvc.perform(get("/api/v1/policies/{id}", hidden)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/policies/{id}", shown)).andExpect(status().isOk());
    }

    @Test
    void 맞춤_혜택과_판정_개수에서_숨은_정책을_뺀다() {
        marker.mark();
        judge(MatchStatus.NEEDS_INFO, List.of("age"));

        List<MatchStatus> statuses = List.of(MatchStatus.NEEDS_INFO);
        assertThat(benefitService.myBenefits(MEMBER, com.example.benefit.benefit.dto.MyBenefitsQuery.all(),
                BenefitSort.RECOMMENDED, 0, 20)).extracting(PolicyCard::policyId).containsExactly(shown);
        assertThat(matches.countListed(MEMBER, statuses, null, null)).isEqualTo(1);
        assertThat(matches.countByStatus(MEMBER)).singleElement().satisfies(row -> assertThat(row.count()).isEqualTo(1));
        assertThat(matches.findMissingFields(MEMBER)).singleElement()
                .satisfies(row -> assertThat(row.policyId()).isEqualTo(shown));
        var judged = matches.findJudgedRows(MEMBER, statuses, true, List.of(), PageRequest.of(0, 1));
        assertThat(judged.getTotalElements()).isEqualTo(1);
        assertThat(judged.getContent().get(0).policyId()).isEqualTo(shown);
        assertThat(matches.findJudgedRows(MEMBER, statuses, false, List.of(hidden), PageRequest.of(0, 1)).getTotalElements())
                .as("정책을 골라 물으면(관심 정책 등) 숨은 정책도 답한다").isEqualTo(1);
    }

    @Test
    void 마감_임박_개수와_대상_아님과_놓친_혜택에서도_뺀다() {
        jdbcClient.sql("UPDATE policies SET apply_end_at = :end").param("end", NOW.plusDays(2)).update();
        marker.mark();
        judge(MatchStatus.NOT_ELIGIBLE, List.of());
        assertThat(matches.countEndingBefore(MEMBER, List.of(MatchStatus.NOT_ELIGIBLE), NOW, NOW.toLocalDate().atStartOfDay(),
                NOW.plusDays(7))).isEqualTo(1);
        assertThat(matches.findExcludedPolicyIds(MEMBER, null, null, Limit.of(10))).hasSize(1);

        judge(MatchStatus.CLOSED, List.of());
        assertThat(missedBenefitService.getMissedBenefits(MEMBER).missed()).hasSize(1);
    }

    private void judge(MatchStatus status, List<String> missing) {
        for (long id : List.of(shown, hidden)) {
            matches.save(PolicyMatch.of(MEMBER, id, status, "[]", missing, 1, false, NOW));
        }
        entityManager.flush();
    }

    private Long duplicateOf(long id) {
        Map<String, Object> row = jdbcClient.sql("SELECT duplicate_of FROM policies WHERE id = :id").param("id", id).query().singleRow();
        return (Long) row.get("DUPLICATE_OF");
    }

    private long insert(String source, String name) {
        long id = insertPolicy(name, "강원특별자치도 정선군", null, null);
        jdbcClient.sql("UPDATE policies SET source = :source, source_policy_id = :sid, updated_at = :at WHERE id = :id")
                .param("source", source).param("sid", source + id).param("at", UPDATED_AT).param("id", id).update();
        return id;
    }
}
