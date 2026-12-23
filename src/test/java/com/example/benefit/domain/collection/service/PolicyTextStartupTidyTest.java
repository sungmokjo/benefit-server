package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter.Result;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 글을 다듬는 규칙이 없을 때 저장한 정책을 서버가 켜질 때 고치는지 본다. */
class PolicyTextStartupTidyTest extends ApiTestSupport {

    private static final LocalDateTime COLLECTED_AT = LocalDateTime.of(2026, 12, 1, 3, 0);

    @Autowired
    private CollectedPolicyWriter writer;

    @Test
    void 저장된_깨진_글자를_고치고_내용_변경_시각은_그대로_둔다() {
        collectBeforeRule("A1", broken());

        new PolicyTextStartupTidy(writer).onStartup();

        Map<String, Object> tidied = policy("A1");
        assertThat(tidied.get("NAME")).isEqualTo("\"노벨 문학도시 장흥을 즐겨라!\" 지역탐방");
        assertThat(tidied.get("SUPPORT_CONTENT")).isEqualTo("교류·협력 지원(7백만원)");
        assertThat(tidied.get("APPLY_URL")).isEqualTo("https://www.jangheung.go.kr/view?id=1&page=2");
        assertThat(tidied.get("MERGE_KEY")).isEqualTo("노벨문학도시장흥을즐겨라지역탐방|장흥군");
        assertThat(tidied.get("UPDATED_AT").toString()).startsWith("2026-12-01 03:00");
    }

    @Test
    void 고친_뒤_원천을_다시_수집해도_내용이_바뀐_것으로_보지_않는다() {
        collectBeforeRule("A1", broken());
        new PolicyTextStartupTidy(writer).onStartup();

        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "A1", clean())).isEqualTo(Result.UNCHANGED);
        assertThat(policy("A1").get("UPDATED_AT").toString()).startsWith("2026-12-01 03:00");
    }

    @Test
    void 서류_원문을_고치면_서류_목록도_고친_글로_다시_채운다() {
        collectBeforeRule("A1", broken());

        new PolicyTextStartupTidy(writer).onStartup();

        List<String> sources = jdbcClient.sql("""
                        SELECT d.source_text FROM policy_documents d JOIN policies p ON p.id = d.policy_id
                        WHERE p.source_policy_id = 'A1' ORDER BY d.sort_order
                        """)
                .query(String.class).list();
        assertThat(sources).isNotEmpty().allSatisfy(source -> assertThat(source).doesNotContain("&", "\uF081", "\uF082"));
    }

    @Test
    void 멀쩡한_정책과_수집하지_않은_정책은_건드리지_않는다() {
        collectBeforeRule("A2", clean());
        long manual = insertPolicy("직접 넣은 &quot;정책&quot;");

        assertThat(writer.tidyAfter(0)).hasValueSatisfying(chunk -> assertThat(chunk.tidied()).isZero());

        assertThat(jdbcClient.sql("SELECT name FROM policies WHERE id = ?").param(manual).query(String.class).single())
                .isEqualTo("직접 넣은 &quot;정책&quot;");
    }

    @Test
    void 고치지_못해도_서버는_계속_켜진다() {
        CollectedPolicyWriter failing = mock(CollectedPolicyWriter.class);
        doThrow(new IllegalStateException("db down")).when(failing).tidyAfter(anyLong());

        assertThatCode(() -> new PolicyTextStartupTidy(failing).onStartup()).doesNotThrowAnyException();
    }

    private static PolicyDraft broken() {
        return PolicyDraft.builder()
                .name("&quot;노벨 문학도시 장흥을 즐겨라!&quot; 지역탐방")
                .organization("장흥군")
                .supportContent("교류&middot;협력 지원(7백만원)\\")
                .applyUrl("https://www.jangheung.go.kr/view?id=1&amp;page=2")
                .documentsText("\uF081 재학증명서\n\uF082 &lsquo;장흥사랑&rsquo; 참가 신청서")
                .build()
                .withDerivedFields();
    }

    private static PolicyDraft clean() {
        return PolicyDraft.builder()
                .name("\"노벨 문학도시 장흥을 즐겨라!\" 지역탐방")
                .organization("장흥군")
                .supportContent("교류·협력 지원(7백만원)")
                .applyUrl("https://www.jangheung.go.kr/view?id=1&page=2")
                .documentsText("① 재학증명서\n② ‘장흥사랑’ 참가 신청서")
                .build()
                .withDerivedFields();
    }

    private void collectBeforeRule(String sourcePolicyId, PolicyDraft draft) {
        writer.upsert(CollectionSource.YOUTH_CENTER, sourcePolicyId, draft);
        jdbcClient.sql("UPDATE policies SET updated_at = :at WHERE source_policy_id = :id")
                .param("at", COLLECTED_AT)
                .param("id", sourcePolicyId)
                .update();
    }

    private Map<String, Object> policy(String sourcePolicyId) {
        return jdbcClient.sql("SELECT * FROM policies WHERE source_policy_id = ?").param(sourcePolicyId).query().singleRow();
    }
}
