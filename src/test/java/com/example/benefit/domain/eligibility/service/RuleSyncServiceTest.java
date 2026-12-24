package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.service.RuleFile.Rule;
import com.example.benefit.domain.eligibility.service.RuleFiles.Loaded;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RuleSyncServiceTest extends ApiTestSupport {

    private static final long MEMBER = 1L;

    @Autowired
    RuleSyncService syncService;

    @Autowired
    RuleRejudger rejudger;

    @Test
    void 규칙_파일을_넣으면_실제_정책에서_판정과_근거가_나온다() throws Exception {
        long policyId = collected("청년 월세 지원", "P1", "만 19세 이상\n34세 이하 청년");
        given(memberProfileReader.read(MEMBER))
                .willReturn(Optional.of(new MemberProfile("11440", Map.of("birthYearMonth", "2004-03"))));
        mockMvc.perform(get("/api/v1/me/policies/{id}/eligibility", policyId).with(member(MEMBER)))
                .andExpect(jsonPath("$.data.status").value("NOT_JUDGED"));

        assertThat(syncService.sync(files(file("P1", 3, age("19,34", "만 19세 이상 34세 이하"))))).containsExactly(policyId);

        mockMvc.perform(get("/api/v1/me/policies/{id}/eligibility", policyId).with(member(MEMBER)))
                .andExpect(jsonPath("$.data.status").value("LIKELY"))
                .andExpect(jsonPath("$.data.ruleVersion").value(3))
                .andExpect(jsonPath("$.data.ruleRecheck").value(false))
                .andExpect(jsonPath("$.data.reasons[*].sentence",
                        hasItem("[충족] 나이: 만 22세 — 기준 '만 19세 이상 34세 이하'")));
    }

    @Test
    void 파일이_그대로면_건드리지_않고_바뀌면_옛_규칙을_내리고_새로_넣는다() {
        long policyId = collected("청년 월세 지원", "P1", "만 19세 이상 34세 이하");
        Loaded first = files(file("P1", 1, age("19,34", "만 19세 이상 34세 이하")));
        syncService.sync(first);
        assertThat(syncService.sync(first)).isEmpty();
        assertThat(rows(policyId)).containsExactly("1 19,34 APPROVED RULE_FILE false");

        assertThat(syncService.sync(files(file("P1", 2, age("19,39", "만 19세 이상 34세 이하"))))).containsExactly(policyId);

        assertThat(rows(policyId)).containsExactly("1 19,34 RETIRED RULE_FILE false", "2 19,39 APPROVED RULE_FILE false");
    }

    @Test
    void 파일이_없어지면_규칙을_내리되_잘못된_파일이_있으면_그대로_둔다() {
        long policyId = collected("청년 월세 지원", "P1", "만 19세 이상 34세 이하");
        long manual = collected("직접 넣은 규칙이 있는 정책", "P2", "본문");
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, condition_name, condition_type, profile_field, rule_operator,
                            rule_value, criterion_text, rule_status)
                        VALUES (:policyId, '나이', 'CORE', 'age', 'LTE', '34', '만 34세 이하', 'APPROVED')
                        """)
                .param("policyId", manual).update();
        syncService.sync(files(file("P1", 1, age("19,34", "만 19세 이상 34세 이하"))));

        assertThat(syncService.sync(new Loaded(List.of(), List.of("YOUTH_CENTER-P1.json")))).isEmpty();
        assertThat(rows(policyId)).containsExactly("1 19,34 APPROVED RULE_FILE false");

        assertThat(syncService.sync(files())).containsExactly(policyId);
        assertThat(rows(policyId)).containsExactly("1 19,34 RETIRED RULE_FILE false");
        assertThat(rows(manual)).as("파일에서 오지 않은 규칙은 내리지 않는다").containsExactly("1 34 APPROVED null false");
    }

    @Test
    void 원문이_바뀌어_발췌가_없어지면_그_규칙으로_계속_판정하되_재검수_전으로_표시한다() {
        long policyId = collected("청년 월세 지원", "P1", "만 19세 이상 34세 이하");
        Loaded files = files(file("P1", 1, age("19,34", "만 19세 이상 34세 이하")));
        syncService.sync(files);

        changeText(policyId, "만 19세 이상 39세 이하");
        assertThat(syncService.sync(files)).containsExactly(policyId);
        assertThat(rows(policyId)).containsExactly("1 19,34 APPROVED RULE_FILE true");
        assertThat(syncService.sync(files)).isEmpty();

        changeText(policyId, "만 19세 이상 34세 이하");
        assertThat(syncService.sync(files)).containsExactly(policyId);
        assertThat(rows(policyId)).containsExactly("1 19,34 APPROVED RULE_FILE false");
    }

    @Test
    void 아직_수집하지_않은_정책은_건너뛰고_다른_원천에_합쳐진_정책은_그_정책에_넣는다() {
        long policyId = collected("청년 월세 지원", "P1", "만 19세 이상 34세 이하");
        jdbcClient.sql("""
                        INSERT INTO policy_merged_sources (source, source_policy_id, policy_id, merged_at)
                        VALUES ('GOV24', 'G9', :policyId, :now)
                        """)
                .param("policyId", policyId).param("now", NOW).update();
        RuleFile merged = new RuleFile(CollectionSource.GOV24, "G9", "청년 월세 지원", 1, "https://www.gov.kr/G9",
                List.of(age("19,34", "만 19세 이상 34세 이하")), List.of());

        assertThat(syncService.sync(files(file("NOT_YET", 1, age("19,34", "만 19~34세")), merged,
                file("P1", 1, age("19,39", "만 19세 이상 34세 이하")))))
                .containsExactly(policyId);

        assertThat(rows(policyId)).as("한 정책에 파일이 둘이면 앞의 것만 쓴다").containsExactly("1 19,34 APPROVED RULE_FILE false");
    }

    @Test
    void 합쳐진_정책의_원천이_모르는_값이면_그_줄만_건너뛰고_나머지_규칙을_넣는다() {
        long policyId = collected("청년 월세 지원", "P1", "만 19세 이상 34세 이하");
        jdbcClient.sql("""
                        INSERT INTO policy_merged_sources (source, source_policy_id, policy_id, merged_at)
                        VALUES ('OLD_SOURCE', 'X1', :policyId, :now)
                        """)
                .param("policyId", policyId).param("now", NOW).update();

        assertThat(syncService.sync(files(file("P1", 1, age("19,34", "만 19세 이상 34세 이하"))))).containsExactly(policyId);
    }

    /** 규칙을 처음 넣으면 다른 지역 정책 수백 건이 한꺼번에 '일부 조건 미충족'이 되어, 이력에 남기면 진짜 변화가 밀려난다. */
    @Test
    void 규칙이_생겨_다른_지역_정책이_일부_미충족이_된_것은_변경_이력에_남기지_않는다() {
        long elsewhere = collected("부산 장학금", "P1", "만 19세 이상 34세 이하");
        long nearby = collected("서울 장학금", "P2", "만 19세 이상 34세 이하");
        given(memberProfileReader.read(MEMBER))
                .willReturn(Optional.of(new MemberProfile("11440", Map.of("birthYearMonth", "2000-03"))));
        jdbcClient.sql("""
                        INSERT INTO user_policy_match (member_id, policy_id, status, reasons_json, rule_version, judged_at)
                        VALUES (1, :elsewhere, 'NOT_ELIGIBLE', '[]', NULL, :before), (1, :nearby, 'NOT_ELIGIBLE', '[]', 1, :before)
                        """)
                .param("elsewhere", elsewhere).param("nearby", nearby).param("before", NOW.minusDays(1)).update();
        Rule region = new Rule(1, GroupLogic.AND, 0, "거주 지역", ConditionType.EXTRA, "sigunguCode", RuleOperator.EQ, "26", null,
                "만 19세 이상 34세 이하");
        Set<Long> policyIds = syncService.sync(files(
                new RuleFile(CollectionSource.YOUTH_CENTER, "P1", "부산 장학금", 1, "https://example.go.kr/P1", List.of(region), List.of()),
                new RuleFile(CollectionSource.YOUTH_CENTER, "P2", "서울 장학금", 2, "https://example.go.kr/P2", List.of(region), List.of())));

        rejudger.rejudge(policyIds);

        assertThat(jdbcClient.sql("SELECT DISTINCT status FROM user_policy_match").query(String.class).list()).containsExactly("PARTIAL");
        assertThat(jdbcClient.sql("SELECT policy_id FROM eligibility_changes").query(Long.class).list()).containsExactly(nearby);
    }

    @Test
    void 규칙이_바뀐_정책의_판정_결과를_고치되_결과가_없는_회원에게는_만들지_않는다() {
        long changed = collected("청년 월세 지원", "P1", "만 19세 이상 34세 이하");
        long other = collected("다른 정책", "P2", "본문");
        given(memberProfileReader.read(MEMBER))
                .willReturn(Optional.of(new MemberProfile("11440", Map.of("birthYearMonth", "1980-03"))));
        jdbcClient.sql("""
                        INSERT INTO user_policy_match (member_id, policy_id, status, reasons_json, judged_at)
                        VALUES (1, :changed, 'LIKELY', '[]', :before), (1, :other, 'LIKELY', '[]', :before)
                        """)
                .param("changed", changed).param("other", other).param("before", NOW.minusDays(1)).update();
        long unjudged = collected("아직 판정하지 않은 정책", "P3", "만 19세 이상 34세 이하");
        Set<Long> policyIds = syncService.sync(files(file("P1", 1, age("19,34", "만 19세 이상 34세 이하")),
                file("P3", 1, age("19,34", "만 19세 이상 34세 이하"))));
        assertThat(policyIds).containsExactlyInAnyOrder(changed, unjudged);

        rejudger.rejudge(policyIds);

        assertThat(jdbcClient.sql("SELECT CONCAT(policy_id, ' ', status) FROM user_policy_match ORDER BY policy_id")
                .query(String.class).list())
                .containsExactly(changed + " " + MatchStatus.NOT_ELIGIBLE, other + " " + MatchStatus.LIKELY);
        assertThat(jdbcClient.sql("SELECT CONCAT(policy_id, ' ', trigger_reason) FROM eligibility_changes").query(String.class).list())
                .containsExactly(changed + " RULES_UPDATED");
    }

    private long collected(String name, String sourcePolicyId, String target) {
        long policyId = insertPolicyWithTexts(name, target, "월 20만 원", null);
        jdbcClient.sql("""
                        UPDATE policies SET source = 'YOUTH_CENTER', source_policy_id = :sourcePolicyId, apply_always_open = TRUE
                        WHERE id = :id
                        """)
                .param("sourcePolicyId", sourcePolicyId).param("id", policyId).update();
        return policyId;
    }

    private void changeText(long policyId, String target) {
        jdbcClient.sql("UPDATE policies SET target_text = :target WHERE id = :id")
                .param("target", target).param("id", policyId).update();
    }

    private List<String> rows(long policyId) {
        return jdbcClient.sql("""
                        SELECT rule_version, rule_value, rule_status, reviewed_by, recheck_required
                          FROM eligibility_rules WHERE policy_id = :policyId ORDER BY id
                        """)
                .param("policyId", policyId)
                .query((rs, rowNum) -> rs.getInt(1) + " " + rs.getString(2) + " " + rs.getString(3) + " " + rs.getString(4) + " "
                        + rs.getBoolean(5))
                .list();
    }

    private static Loaded files(RuleFile... files) {
        return new Loaded(List.of(files), List.of());
    }

    private static RuleFile file(String sourcePolicyId, int version, Rule... rules) {
        return new RuleFile(CollectionSource.YOUTH_CENTER, sourcePolicyId, "정책", version, "https://www.youthcenter.go.kr/1",
                List.of(rules), List.of());
    }

    private static Rule age(String value, String excerpt) {
        return new Rule(1, GroupLogic.AND, 0, "나이", ConditionType.CORE, "age", RuleOperator.BETWEEN, value, null, excerpt);
    }
}
