package com.example.benefit.domain.collection.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.CollectionRunExecutor;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicySourceAdapter;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.collection.service.SourceKeyException;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@Import(CollectionAdminApiTest.FakeAdapterConfig.class)
class CollectionAdminApiTest extends ApiTestSupport {

    @Autowired
    FakeYouthCenterAdapter adapter;

    @Autowired
    CollectionRunExecutor executor;

    @BeforeEach
    void resetAdapter() {
        adapter.failingHealthChecks.set(0);
        adapter.healthChecks.set(0);
        adapter.payloads.clear();
        adapter.fetchError = null;
        adapter.healthError = null;
    }

    @Test
    void 수집을_요청하면_202와_실행_ID를_주고_잠금_실행_기록_감사_로그를_남긴다() throws Exception {
        run(editor("op_kim"), "YOUTH_CENTER", """
                {"mode": "INCREMENTAL", "since": "2026-12-01"}
                """)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.runId").value("run_YOUTH_CENTER_20261217_1000"))
                .andExpect(jsonPath("$.data.status").value("RUNNING"));

        assertThat(sourceRow("YOUTH_CENTER").get("RUNNING_RUN_ID")).isEqualTo("run_YOUTH_CENTER_20261217_1000");
        Map<String, Object> runRow = jdbcClient.sql("SELECT * FROM collection_runs WHERE run_id = 'run_YOUTH_CENTER_20261217_1000'")
                .query().singleRow();
        assertThat(runRow.get("STATUS")).isEqualTo("RUNNING");
        assertThat(runRow.get("REQUESTED_BY")).isEqualTo("op_kim");
        assertThat(runRow.get("SINCE_DATE").toString()).isEqualTo("2026-12-01");
        assertThat(jdbcClient.sql("SELECT actor FROM audit_logs WHERE action = 'COLLECTION_RUN' AND target_id = 'YOUTH_CENTER'")
                .query(String.class).list()).containsExactly("op_kim");
    }

    @Test
    void 같은_원천이_수집_중이면_409다() throws Exception {
        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isAccepted());

        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("COLLECTION_RUNNING"));
    }

    @Test
    void 오래된_잠금은_중단된_수집으로_정리하고_새로_시작한다() throws Exception {
        jdbcClient.sql("""
                        INSERT INTO collection_runs (run_id, source, run_mode, status, requested_by, started_at)
                        VALUES ('run_old', 'YOUTH_CENTER', 'FULL', 'RUNNING', 'op', :startedAt)
                        """)
                .param("startedAt", NOW.minusHours(7)).update();
        jdbcClient.sql("UPDATE collection_sources SET running_run_id = 'run_old' WHERE source = 'YOUTH_CENTER'").update();

        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isAccepted());

        assertThat(jdbcClient.sql("SELECT status FROM collection_runs WHERE run_id = 'run_old'").query(String.class).single())
                .isEqualTo("FAILED");
    }

    @Test
    void 수동_입력_원천이나_없는_원천은_400이다() throws Exception {
        run(editor(), "MANUAL", "{\"mode\": \"FULL\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("source"));
        run(editor(), "NOPE", "{\"mode\": \"FULL\"}").andExpect(status().isBadRequest());
        run(editor(), "YOUTH_CENTER", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("mode"));
    }

    @Test
    void 어댑터가_없는_원천은_503이다() throws Exception {
        run(editor(), "GOV24", "{\"mode\": \"FULL\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("EXTERNAL_API_FAILED"));
    }

    @Test
    void 원천이_응답하지_않으면_재시도_후_503이고_원천을_STALE로_표시한다() throws Exception {
        adapter.failingHealthChecks.set(5);

        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("EXTERNAL_API_FAILED"));

        assertThat(adapter.healthChecks.get()).isEqualTo(3);
        assertThat(sourceRow("YOUTH_CENTER").get("SOURCE_STATUS")).isEqualTo("STALE");
        assertThat(sourceRow("YOUTH_CENTER").get("RUNNING_RUN_ID")).isNull();
    }

    @Test
    void 응답_형식_변경으로_멈춘_원천도_수동_수집은_받는다() throws Exception {
        jdbcClient.sql("UPDATE collection_sources SET source_status = 'STOPPED' WHERE source = 'YOUTH_CENTER'").update();

        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isAccepted());

        assertThat(sourceRow("YOUTH_CENTER").get("RUNNING_RUN_ID")).isEqualTo("run_YOUTH_CENTER_20261217_1000");
    }

    @Test
    void 상태_확인에서_인증키를_받지_않으면_재시도하지_않고_경보를_남긴다() throws Exception {
        adapter.healthError = new SourceKeyException("HTTP 401 등록되지 않은 인증키");

        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("EXTERNAL_API_FAILED"));

        assertThat(adapter.healthChecks.get()).isEqualTo(1);
        assertThat(sourceRow("YOUTH_CENTER").get("SOURCE_STATUS")).isEqualTo("STALE");
        assertThat(jdbcClient.sql("SELECT detail FROM audit_logs WHERE action = 'COLLECTION_KEY_ALERT' AND target_id = 'YOUTH_CENTER'")
                .query(String.class).single()).contains("HTTP 401");
    }

    @Test
    void 상태_확인에서_응답_형식이_바뀐_걸_알면_수집을_멈추고_경보를_남긴다() throws Exception {
        adapter.healthError = new SourceFormatException("문서에서 자료 파일을 찾지 못했어요");

        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isServiceUnavailable());

        assertThat(adapter.healthChecks.get()).isEqualTo(1);
        assertThat(sourceRow("YOUTH_CENTER").get("SOURCE_STATUS")).isEqualTo("STOPPED");
        assertThat(jdbcClient.sql("SELECT detail FROM audit_logs WHERE action = 'COLLECTION_STOPPED' AND target_id = 'YOUTH_CENTER'")
                .query(String.class).single()).contains("자료 파일을 찾지 못했어요");
    }

    @Test
    void 일시적인_실패는_재시도로_넘어간다() throws Exception {
        adapter.failingHealthChecks.set(2);

        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isAccepted());

        assertThat(adapter.healthChecks.get()).isEqualTo(3);
    }

    @Test
    void 회원은_수집을_요청할_수_없다() throws Exception {
        run(member(1L), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isUnauthorized());
    }

    @Test
    void 수집하면_같은_내용은_한_번만_쌓고_성공을_기록한다() throws Exception {
        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isAccepted());
        adapter.payloads.addAll(List.of(new RawPolicy("P-1", "{\"name\":\"A\"}"), new RawPolicy("P-1", "{\"name\":\"A\"}"),
                new RawPolicy("P-2", "{\"name\":\"B\"}")));

        executor.run(adapter, "run_YOUTH_CENTER_20261217_1000", RunMode.FULL, null);

        Map<String, Object> runRow = jdbcClient.sql("SELECT * FROM collection_runs WHERE run_id = 'run_YOUTH_CENTER_20261217_1000'")
                .query().singleRow();
        assertThat(runRow.get("STATUS")).isEqualTo("SUCCEEDED");
        assertThat(runRow.get("FETCHED_COUNT")).isEqualTo(3);
        assertThat(runRow.get("STORED_COUNT")).isEqualTo(2);
        assertThat(sourceRow("YOUTH_CENTER").get("RUNNING_RUN_ID")).isNull();
        assertThat(sourceRow("YOUTH_CENTER").get("SOURCE_STATUS")).isEqualTo("OK");
        assertThat(sourceRow("YOUTH_CENTER").get("LAST_SUCCESS_AT")).isNotNull();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM policy_raw WHERE source = 'YOUTH_CENTER'").query(Long.class).single())
                .isEqualTo(2);
    }

    @Test
    void 수집_중_오류가_나면_실패를_기록하고_원천을_STALE로_표시한다() throws Exception {
        run(editor(), "YOUTH_CENTER", "{\"mode\": \"FULL\"}").andExpect(status().isAccepted());
        adapter.fetchError = new IllegalStateException("upstream 500");

        executor.run(adapter, "run_YOUTH_CENTER_20261217_1000", RunMode.FULL, null);

        Map<String, Object> runRow = jdbcClient.sql("SELECT * FROM collection_runs WHERE run_id = 'run_YOUTH_CENTER_20261217_1000'")
                .query().singleRow();
        assertThat(runRow.get("STATUS")).isEqualTo("FAILED");
        assertThat(runRow.get("ERROR_MESSAGE")).isEqualTo("IllegalStateException: upstream 500");
        assertThat(sourceRow("YOUTH_CENTER").get("SOURCE_STATUS")).isEqualTo("STALE");
        assertThat(sourceRow("YOUTH_CENTER").get("RUNNING_RUN_ID")).isNull();
    }

    @Test
    void 시작한_수집이_끝났는지와_받은_건수를_최근_실행에서_본다() throws Exception {
        run(editor(), "YOUTH_CENTER", "{\"mode\": \"INCREMENTAL\", \"since\": \"2026-12-01\"}").andExpect(status().isAccepted());

        recentRuns(editor())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].runId").value("run_YOUTH_CENTER_20261217_1000"))
                .andExpect(jsonPath("$.data.items[0].source").value("YOUTH_CENTER"))
                .andExpect(jsonPath("$.data.items[0].mode").value("INCREMENTAL"))
                .andExpect(jsonPath("$.data.items[0].since").value("2026-12-01"))
                .andExpect(jsonPath("$.data.items[0].status").value("RUNNING"))
                .andExpect(jsonPath("$.data.items[0].startedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].finishedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].fetchedCount").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].errorMessage").value(nullValue()));

        adapter.payloads.addAll(List.of(new RawPolicy("P-1", "{\"name\":\"A\"}"), new RawPolicy("P-1", "{\"name\":\"A\"}")));
        executor.run(adapter, "run_YOUTH_CENTER_20261217_1000", RunMode.INCREMENTAL, null);

        recentRuns(editor())
                .andExpect(jsonPath("$.data.items[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.items[0].finishedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].fetchedCount").value(2))
                .andExpect(jsonPath("$.data.items[0].storedCount").value(1));
    }

    @Test
    void 실패한_수집은_까닭을_주고_서버가_꺼져_끊긴_수집도_실패로_준다() throws Exception {
        insertRun("run_dead", "RUNNING", NOW.minusHours(7), null);
        insertRun("run_failed", "FAILED", NOW.minusHours(2), "IllegalStateException: upstream 500");
        insertRun("run_now", "RUNNING", NOW.minusHours(1), null);

        recentRuns(editor())
                .andExpect(jsonPath("$.data.items", hasSize(3)))
                .andExpect(jsonPath("$.data.items[0].runId").value("run_now"))
                .andExpect(jsonPath("$.data.items[0].status").value("RUNNING"))
                .andExpect(jsonPath("$.data.items[1].runId").value("run_failed"))
                .andExpect(jsonPath("$.data.items[1].status").value("FAILED"))
                .andExpect(jsonPath("$.data.items[1].errorMessage").value("IllegalStateException: upstream 500"))
                .andExpect(jsonPath("$.data.items[2].runId").value("run_dead"))
                .andExpect(jsonPath("$.data.items[2].status").value("FAILED"))
                .andExpect(jsonPath("$.data.items[2].errorMessage").value("중단된 수집(잠금 만료)"))
                .andExpect(jsonPath("$.data.items[2].finishedAt").value(nullValue()));
    }

    @Test
    void 최근_실행은_20건까지_주고_회원은_볼_수_없다() throws Exception {
        for (int i = 1; i <= 21; i++) {
            insertRun("run_" + i, "SUCCEEDED", NOW.minusDays(i), null);
        }

        recentRuns(editor())
                .andExpect(jsonPath("$.data.items", hasSize(20)))
                .andExpect(jsonPath("$.data.items[0].runId").value("run_1"))
                .andExpect(jsonPath("$.data.items[19].runId").value("run_20"));
        recentRuns(member(1L)).andExpect(status().isUnauthorized());
    }

    private ResultActions recentRuns(RequestPostProcessor auth) throws Exception {
        return mockMvc.perform(get("/api/v1/admin/collection/runs").with(auth));
    }

    private void insertRun(String runId, String status, LocalDateTime startedAt, String error) {
        jdbcClient.sql("""
                        INSERT INTO collection_runs (run_id, source, run_mode, status, requested_by, started_at, error_message)
                        VALUES (:runId, 'YOUTH_CENTER', 'FULL', :status, 'op', :startedAt, :error)
                        """)
                .param("runId", runId).param("status", status).param("startedAt", startedAt).param("error", error).update();
    }

    private ResultActions run(RequestPostProcessor auth, String source, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/collection/sources/{source}/runs", source).with(auth)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Map<String, Object> sourceRow(String source) {
        return jdbcClient.sql("SELECT * FROM collection_sources WHERE source = :source").param("source", source).query().singleRow();
    }

    @TestConfiguration
    static class FakeAdapterConfig {

        @Bean
        FakeYouthCenterAdapter fakeYouthCenterAdapter() {
            return new FakeYouthCenterAdapter();
        }
    }

    static class FakeYouthCenterAdapter implements PolicySourceAdapter {

        final AtomicInteger failingHealthChecks = new AtomicInteger();
        final AtomicInteger healthChecks = new AtomicInteger();
        final List<RawPolicy> payloads = new ArrayList<>();
        RuntimeException fetchError;
        RuntimeException healthError;

        @Override
        public CollectionSource source() {
            return CollectionSource.YOUTH_CENTER;
        }

        @Override
        public void healthCheck() {
            healthChecks.incrementAndGet();
            if (healthError != null) {
                throw healthError;
            }
            if (failingHealthChecks.getAndDecrement() > 0) {
                throw new IllegalStateException("unreachable");
            }
        }

        @Override
        public List<RawPolicy> fetch(RunMode mode, LocalDate since) {
            if (fetchError != null) {
                throw fetchError;
            }
            return List.copyOf(payloads);
        }

        @Override
        public Optional<PolicyDraft> normalize(RawPolicy raw) {
            return Optional.of(PolicyDraft.builder().name("정책 " + raw.sourceId()).build());
        }
    }
}
