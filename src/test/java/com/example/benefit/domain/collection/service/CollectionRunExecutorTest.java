package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.adapter.CollectedHistory;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter.Result;
import com.example.benefit.domain.collection.repository.PolicyRawRepository;
import com.example.benefit.domain.policy.service.SourceHash;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CollectionRunExecutorTest extends ApiTestSupport {

    private static final String RUN_ID = "run_GOV24_20261217_1000";

    @Autowired
    CollectionRunExecutor executor;

    @Autowired
    CollectedPolicyWriter writer;

    @Autowired
    List<PolicySourceAdapter> adapters;

    @Autowired
    PolicyRawRepository rawRepository;

    @Autowired
    CollectedHistory history;

    @Test
    void 원천_어댑터는_다섯_개이고_인증키가_없으면_꺼져_있다() {
        assertThat(adapters).filteredOn(adapter -> adapter.source() != CollectionSource.MANUAL)
                .extracting(PolicySourceAdapter::source)
                .contains(CollectionSource.GOV24, CollectionSource.BOKJIRO_CENTRAL, CollectionSource.BOKJIRO_LOCAL,
                        CollectionSource.YOUTH_CENTER, CollectionSource.KOSAF);
        assertThat(adapters).filteredOn(adapter -> adapter.getClass().getPackageName().endsWith(".adapter"))
                .hasSize(5)
                .allSatisfy(adapter -> assertThat(adapter.enabled()).isFalse());
    }

    @Test
    void 원천_정책별로_새_내용을_마지막으로_쌓은_날을_돌려준다() {
        LocalDateTime earlier = LocalDateTime.of(2026, 12, 10, 3, 0);
        LocalDateTime later = LocalDateTime.of(2026, 12, 15, 3, 0);
        rawRepository.insertIfNew(CollectionSource.BOKJIRO_CENTRAL, "WLF1", "run_a", SourceHash.of("1"), "{}", earlier);
        rawRepository.insertIfNew(CollectionSource.BOKJIRO_CENTRAL, "WLF1", "run_b", SourceHash.of("2"), "{}", later);
        rawRepository.insertIfNew(CollectionSource.BOKJIRO_CENTRAL, "WLF2", "run_a", SourceHash.of("3"), "{}", earlier);
        rawRepository.insertIfNew(CollectionSource.BOKJIRO_LOCAL, "WLF3", "run_a", SourceHash.of("4"), "{}", later);

        assertThat(history.lastCollectedDates(CollectionSource.BOKJIRO_CENTRAL))
                .containsExactlyInAnyOrderEntriesOf(Map.of("WLF1", later.toLocalDate(), "WLF2", earlier.toLocalDate()));
    }

    @Test
    void 정규화본을_처음이면_넣고_내용이_같으면_건드리지_않고_바뀌면_고친다() {
        PolicyDraft first = draft("청년 월세 지원", "만 19~34세", LocalDateTime.of(2026, 12, 15, 9, 30));

        assertThat(writer.upsert(CollectionSource.GOV24, "A100", first)).isEqualTo(Result.CREATED);
        Map<String, Object> created = policy("GOV24", "A100");
        assertThat(created.get("NAME")).isEqualTo("청년 월세 지원");
        assertThat(created.get("POLICY_TYPE")).isEqualTo("CASH");
        assertThat(created.get("TARGET_TEXT")).isEqualTo("만 19~34세");
        assertThat(created.get("APPLY_PLACE_TEXT")).isEqualTo("관할 주민센터");
        assertThat(created.get("DOCUMENTS_TEXT")).isEqualTo("임대차계약서");
        assertThat(created.get("APPLY_ALWAYS_OPEN")).isEqualTo(false);
        assertThat(created.get("SOURCE_MODIFIED_AT").toString()).startsWith("2026-12-15 09:30");

        // 원천 수정 시각만 다르면 내용이 같은 것이라 행을 건드리지 않는다
        assertThat(writer.upsert(CollectionSource.GOV24, "A100",
                draft("청년 월세 지원", "만 19~34세", LocalDateTime.of(2026, 12, 16, 8, 0)))).isEqualTo(Result.UNCHANGED);
        assertThat(policy("GOV24", "A100").get("SOURCE_MODIFIED_AT").toString()).startsWith("2026-12-15 09:30");

        assertThat(writer.upsert(CollectionSource.GOV24, "A100",
                draft("청년 월세 지원", "만 19~39세", LocalDateTime.of(2026, 12, 16, 8, 0)))).isEqualTo(Result.UPDATED);
        Map<String, Object> updated = policy("GOV24", "A100");
        assertThat(updated.get("ID")).isEqualTo(created.get("ID"));
        assertThat(updated.get("TARGET_TEXT")).isEqualTo("만 19~39세");
        assertThat(updated.get("SOURCE_MODIFIED_AT").toString()).startsWith("2026-12-16 08:00");

        // 원천이 다르면 같은 ID라도 다른 정책이다(자동 병합 안 함)
        assertThat(writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "A100", first)).isEqualTo(Result.CREATED);
    }

    @Test
    void 수집하면_원문을_쌓고_정규화한_정책을_넣는다() {
        startRun();
        FakeAdapter adapter = new FakeAdapter();
        adapter.add("A100", draft("청년 월세 지원", "만 19~34세", null));
        adapter.add("B200", draft("청년 도약 계좌", "만 19~34세 근로 청년", null));

        executor.run(adapter, RUN_ID, RunMode.FULL, null);

        Map<String, Object> run = run();
        assertThat(run.get("STATUS")).isEqualTo("SUCCEEDED");
        assertThat(jdbcClient.sql("SELECT running_run_id FROM collection_sources WHERE source = 'GOV24'")
                .query(String.class).optional()).isEmpty();
        assertThat(run.get("FETCHED_COUNT")).isEqualTo(2);
        assertThat(run.get("STORED_COUNT")).isEqualTo(2);
        assertThat(policy("GOV24", "A100").get("NAME")).isEqualTo("청년 월세 지원");
        assertThat(policy("GOV24", "B200").get("NAME")).isEqualTo("청년 도약 계좌");
    }

    @Test
    void 정규화하지_못한_응답은_건너뛰고_나머지는_넣는다() {
        startRun();
        FakeAdapter adapter = new FakeAdapter();
        adapter.add("A100", draft("청년 월세 지원", "만 19~34세", null));
        adapter.addBroken("B200");

        executor.run(adapter, RUN_ID, RunMode.FULL, null);

        assertThat(run().get("STATUS")).isEqualTo("SUCCEEDED");
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM policy_raw WHERE source = 'GOV24'").query(Long.class).single())
                .isEqualTo(2);
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM policies WHERE source = 'GOV24'").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void 하나도_정규화하지_못하면_응답_형식이_바뀐_것으로_보고_실패로_남긴다() {
        startRun();
        FakeAdapter adapter = new FakeAdapter();
        adapter.addBroken("A100");
        adapter.addBroken("B200");

        executor.run(adapter, RUN_ID, RunMode.FULL, null);

        Map<String, Object> run = run();
        assertThat(run.get("STATUS")).isEqualTo("FAILED");
        assertThat((String) run.get("ERROR_MESSAGE")).contains("하나도 정책으로 바꾸지 못했어요");
        assertThat(jdbcClient.sql("SELECT source_status FROM collection_sources WHERE source = 'GOV24'")
                .query(String.class).single()).isEqualTo("STALE");
    }

    private static PolicyDraft draft(String name, String target, LocalDateTime sourceModifiedAt) {
        return PolicyDraft.builder()
                .name(name)
                .organization("국토교통부")
                .policyType(PolicyType.CASH)
                .applyStartAt(LocalDateTime.of(2026, 12, 1, 0, 0))
                .applyEndAt(LocalDateTime.of(2026, 12, 31, 23, 59, 59))
                .applyPlaceText("관할 주민센터")
                .targetText(target)
                .documentsText("임대차계약서")
                .sourceModifiedAt(sourceModifiedAt)
                .build();
    }

    private void startRun() {
        jdbcClient.sql("""
                        INSERT INTO collection_runs (run_id, source, run_mode, status, requested_by, started_at)
                        VALUES (:runId, 'GOV24', 'FULL', 'RUNNING', 'op', :startedAt)
                        """)
                .param("runId", RUN_ID)
                .param("startedAt", NOW)
                .update();
        jdbcClient.sql("UPDATE collection_sources SET running_run_id = :runId WHERE source = 'GOV24'")
                .param("runId", RUN_ID)
                .update();
    }

    private Map<String, Object> run() {
        return jdbcClient.sql("SELECT * FROM collection_runs WHERE run_id = :runId").param("runId", RUN_ID).query().singleRow();
    }

    private Map<String, Object> policy(String source, String sourcePolicyId) {
        return jdbcClient.sql("SELECT * FROM policies WHERE source = :source AND source_policy_id = :sourcePolicyId")
                .param("source", source)
                .param("sourcePolicyId", sourcePolicyId)
                .query().singleRow();
    }

    /** 정부24 흉내: 응답 글이 'broken'이면 정규화에서 예외. */
    private static class FakeAdapter implements PolicySourceAdapter {

        private final List<RawPolicy> payloads = new ArrayList<>();
        private final Map<String, PolicyDraft> drafts = new HashMap<>();

        void add(String sourceId, PolicyDraft draft) {
            payloads.add(new RawPolicy(sourceId, "{\"id\":\"" + sourceId + "\"}"));
            drafts.put(sourceId, draft);
        }

        void addBroken(String sourceId) {
            payloads.add(new RawPolicy(sourceId, "broken"));
        }

        @Override
        public CollectionSource source() {
            return CollectionSource.GOV24;
        }

        @Override
        public void healthCheck() {
        }

        @Override
        public List<RawPolicy> fetch(RunMode mode, LocalDate since) {
            return List.copyOf(payloads);
        }

        @Override
        public Optional<PolicyDraft> normalize(RawPolicy raw) {
            if ("broken".equals(raw.payload())) {
                throw new IllegalStateException("unexpected payload");
            }
            return Optional.ofNullable(drafts.get(raw.sourceId()));
        }
    }
}
