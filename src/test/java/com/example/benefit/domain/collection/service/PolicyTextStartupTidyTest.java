package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter.Result;
import com.example.benefit.domain.document.service.PolicyDocumentFiller;
import com.example.benefit.support.ApiTestSupport;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;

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
    void 신청_방법_글을_고치면_거기서_찾은_서류도_고친_글로_다시_채운다() {
        collectBeforeRule("A1", clean().toBuilder().documentsText(null).applyMethodText("구비서류 : &lsquo;장흥사랑&rsquo; 재학증명서").build());

        new PolicyTextStartupTidy(writer).onStartup();

        assertThat(jdbcClient.sql("SELECT d.source_text FROM policy_documents d JOIN policies p ON p.id = d.policy_id WHERE p.source_policy_id = 'A1'")
                .query(String.class).list()).containsExactly("‘장흥사랑’ 재학증명서");
    }

    @Test
    void 다듬으면_남는_글이_없는_칸은_비우고_다시_수집해도_그대로로_본다() {
        collectBeforeRule("A1", clean().toBuilder().contactText("&nbsp;").documentsText("&nbsp;").build());

        new PolicyTextStartupTidy(writer).onStartup();

        assertThat(policy("A1").get("CONTACT_TEXT")).isNull();
        assertThat(policy("A1").get("DOCUMENTS_TEXT")).isNull();
        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "A1", clean().toBuilder().documentsText(null).build()))
                .isEqualTo(Result.UNCHANGED);
    }

    @Test
    void 고치기_전에_수집이_먼저_닿아도_글만_고치고_내용이_바뀐_것으로_보지_않는다() {
        collectBeforeRule("A1", broken());

        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "A1", clean())).isEqualTo(Result.UNCHANGED);

        assertThat(policy("A1").get("NAME")).isEqualTo("\"노벨 문학도시 장흥을 즐겨라!\" 지역탐방");
        assertThat(policy("A1").get("UPDATED_AT").toString()).startsWith("2026-12-01 03:00");
        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "A1", clean().toBuilder().supportContent("교류·협력 지원(8백만원)").build()))
                .isEqualTo(Result.UPDATED);
    }

    @Test
    void 길이에_맞춰_자른_글도_풀어서_길이만_달라졌으면_내용이_바뀐_것으로_보지_않는다() {
        String contact = "시&middot;군 문의처 " + "가나다라마바사아자차".repeat(60);
        // 두 번째 글은 HTML 표기 중간에서 잘린다
        for (String source : List.of(contact, "가".repeat(495) + "&middot;" + "나".repeat(100))) {
            String id = "A" + source.length();
            collectBeforeRule(id, clean().toBuilder().contactText(source).build());
            new PolicyTextStartupTidy(writer).onStartup();

            assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, id, clean().toBuilder().contactText(PolicyTexts.tidy(source)).build()))
                    .isEqualTo(Result.UNCHANGED);
            assertThat((String) policy(id).get("CONTACT_TEXT")).hasSize(500).doesNotContain("&");
            assertThat(policy(id).get("UPDATED_AT").toString()).startsWith("2026-12-01 03:00");
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "없음", value = {
            // 원천 | 예전 규칙으로 저장한 신청 기간 | 시작 | 마감 | 남는 글
            "GOV24 | 2026.12.01 &sim; 2026.12.31 | 2026-12-01T00:00 | 2026-12-31T23:59:59 | 없음",
            "GOV24 | 2026.12.01 &sim; 2026.12.31 (선착순) | 2026-12-01T00:00 | 2026-12-31T23:59:59 | 2026.12.01 ∼ 2026.12.31 (선착순)",
            "GOV24 | 2026.&nbsp;12.&nbsp;31까지 | 없음 | 2026-12-31T23:59:59 | 2026. 12. 31까지",
            "GOV24 | 시&middot;군&middot;구별 상이 | 없음 | 없음 | 시·군·구별 상이",
            "YOUTH_CENTER | 20260101&nbsp;&sim;&nbsp;20260131 | 2026-01-01T00:00 | 2026-01-31T23:59:59 | 없음",
            "YOUTH_CENTER | 20200101 ~ 20200131, 20990101 ~ 20990131 (1&middot;2차) | 2099-01-01T00:00 | 2099-01-31T23:59:59 "
                    + "| 20200101 ~ 20200131, 20990101 ~ 20990131 (1·2차)",
            "KOSAF | 2026.&nbsp;3.&nbsp;2 ~ 2026.&nbsp;3.&nbsp;31 | 2026-03-02T00:00 | 2026-03-31T23:59:59 | 없음",
            "KOSAF | 2026.&nbsp;3.&nbsp;2 ~ 별도&nbsp;공지 | 없음 | 없음 | 2026. 3. 2 ~ 별도 공지"
    })
    void 신청_기간_글을_고치면_시작일과_마감일도_다시_읽는다(CollectionSource source, String stored, LocalDateTime start,
                                              LocalDateTime end, String text) {
        PolicyDraft old = clean().toBuilder().applyPeriodText(stored).build();
        PolicyDraft collected = clean().toBuilder().applyStartAt(start).applyEndAt(end).applyPeriodText(text).build();
        collectBeforeRule(source, "A1", old);
        collectBeforeRule(source, "A2", old.toBuilder().name("수집이 먼저 닿은 정책").build());

        assertThat(writer.upsert(source, "A2", collected.toBuilder().name("수집이 먼저 닿은 정책").build())).isEqualTo(Result.UNCHANGED);
        new PolicyTextStartupTidy(writer).onStartup();

        for (String id : List.of("A1", "A2")) {
            assertThat(period(id)).as(id).isEqualTo(Arrays.asList(start, end, text));
            assertThat(policy(id).get("UPDATED_AT").toString()).startsWith("2026-12-01 03:00");
        }
        assertThat(writer.upsert(source, "A1", collected)).isEqualTo(Result.UNCHANGED);
    }

    @Test
    void 잘린_신청_기간은_뒤의_날짜를_알_수_없으니_저장된_날짜를_그대로_둔다() {
        LocalDateTime start = LocalDateTime.of(2026, 3, 1, 0, 0);
        collectBeforeRule("A1", clean().toBuilder().applyStartAt(start)
                .applyPeriodText("2026.12.01 &sim; 2026.12.31 " + "가".repeat(600)).build());

        new PolicyTextStartupTidy(writer).onStartup();

        assertThat(period("A1").subList(0, 2)).containsExactly(start, null);
        assertThat((String) period("A1").get(2)).startsWith("2026.12.01 ∼ 2026.12.31 가").endsWith("…");
    }

    @Test
    void 운영자가_직접_넣은_정책은_글만_고치고_넣은_날짜는_그대로_둔다() {
        LocalDateTime start = LocalDateTime.of(2026, 3, 1, 0, 0);
        collectBeforeRule(CollectionSource.MANUAL, "A1", clean().toBuilder().applyStartAt(start)
                .applyPeriodText("1&middot;2차로 나눠 모집").build());

        new PolicyTextStartupTidy(writer).onStartup();

        assertThat(period("A1")).isEqualTo(Arrays.asList(start, null, "1·2차로 나눠 모집"));
    }

    @Test
    void 정책_하나를_고치지_못해도_나머지는_고친다() {
        collectBeforeRule("A1", broken());
        collectBeforeRule("A2", broken());
        PolicyDocumentFiller failingOnce = mock(PolicyDocumentFiller.class);
        doThrow(new CannotAcquireLockException("deadlock")).doNothing().when(failingOnce).fill(anyLong());

        new PolicyTextStartupTidy(new CollectedPolicyWriter(jdbcClient, failingOnce, Clock.systemDefaultZone())).onStartup();

        assertThat(policy("A2").get("SUPPORT_CONTENT")).isEqualTo("교류·협력 지원(7백만원)");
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

    private List<Object> period(String sourcePolicyId) {
        return jdbcClient.sql("SELECT apply_start_at, apply_end_at, apply_period_text FROM policies WHERE source_policy_id = ?")
                .param(sourcePolicyId)
                .query((rs, rowNum) -> Arrays.<Object>asList(rs.getObject(1, LocalDateTime.class),
                        rs.getObject(2, LocalDateTime.class), rs.getString(3)))
                .single();
    }

    private void collectBeforeRule(String sourcePolicyId, PolicyDraft draft) {
        collectBeforeRule(CollectionSource.YOUTH_CENTER, sourcePolicyId, draft);
    }

    private void collectBeforeRule(CollectionSource source, String sourcePolicyId, PolicyDraft draft) {
        writer.upsert(source, sourcePolicyId, draft);
        jdbcClient.sql("UPDATE policies SET updated_at = :at WHERE source_policy_id = :id")
                .param("at", COLLECTED_AT)
                .param("id", sourcePolicyId)
                .update();
    }

    private Map<String, Object> policy(String sourcePolicyId) {
        return jdbcClient.sql("SELECT * FROM policies WHERE source_policy_id = ?").param(sourcePolicyId).query().singleRow();
    }
}
