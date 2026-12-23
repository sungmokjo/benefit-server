package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.adapter.CollectedHistory;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter.Result;
import com.example.benefit.domain.collection.repository.PolicyRawRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.policy.service.SourceHash;
import com.example.benefit.support.ApiTestSupport;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

@RecordApplicationEvents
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

    @Autowired
    CollectionAlerts alerts;

    @Autowired
    Clock clock;

    @Autowired
    PolicyRepository policyRepository;

    @Autowired
    ApplicationEvents events;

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

        // 원천이 다르면 같은 ID라도 다른 정책이다
        assertThat(writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "A100", draft("청년 도약 계좌", "만 19~34세 근로 청년", null)))
                .isEqualTo(Result.CREATED);
    }

    @Test
    void 분야와_금액을_넣고_뽑은_값만_바뀌면_그_열만_고치고_내용_변경_시각은_그대로_둔다() {
        PolicyDraft first = draft("청년 월세 지원", "만 19~34세", null).toBuilder()
                .sourceCategory("주거·자립")
                .supportContent("월 최대 20만 원 지원")
                .build()
                .withDerivedFields();
        assertThat(writer.upsert(CollectionSource.GOV24, "A100", first)).isEqualTo(Result.CREATED);
        Map<String, Object> created = policy("GOV24", "A100");
        assertThat(created.get("CATEGORY")).isEqualTo("HOUSING");
        assertThat(created.get("AMOUNT_TEXT")).isEqualTo("월 최대 20만 원 지원");
        assertThat(created.get("AMOUNT_VALUE")).isEqualTo(200_000L);
        assertThat(created.get("AMOUNT_CYCLE")).isEqualTo("MONTHLY");
        assertThat(created.get("AMOUNT_EXACT")).isEqualTo(false);
        jdbcClient.sql("UPDATE policies SET updated_at = :old WHERE source = 'GOV24' AND source_policy_id = 'A100'")
                .param("old", LocalDateTime.of(2026, 1, 1, 0, 0))
                .update();

        // 뽑는 규칙이 바뀐 것처럼 분야만 다르면 그 열만 고치고 updated_at('내용 변경' 알림 기준)은 그대로
        assertThat(writer.upsert(CollectionSource.GOV24, "A100", first.toBuilder().category(Category.LIVING).build()))
                .isEqualTo(Result.UNCHANGED);
        Map<String, Object> rederived = policy("GOV24", "A100");
        assertThat(rederived.get("CATEGORY")).isEqualTo("LIVING");
        assertThat(rederived.get("UPDATED_AT").toString()).startsWith("2026-01-01 00:00");

        // 원문이 바뀌면 updated_at이 움직인다
        assertThat(writer.upsert(CollectionSource.GOV24, "A100", first.toBuilder().targetText("만 19~39세").build()))
                .isEqualTo(Result.UPDATED);
        assertThat(policy("GOV24", "A100").get("UPDATED_AT").toString()).doesNotStartWith("2026-01-01");
    }

    @Test
    void 정부24_지원조건은_원천_값으로_맞추고_지원조건이_없는_원천은_건드리지_않는다() {
        PolicyDraft draft = draft("청년 월세 지원", "만 19~34세", null).toBuilder()
                .supportConditions(Map.of("JA0101", "Y", "JA0110", "19"))
                .build();
        writer.upsert(CollectionSource.GOV24, "A100", draft);
        assertThat(conditions("A100")).containsExactlyInAnyOrderEntriesOf(Map.of("JA0101", "Y", "JA0110", "19"));

        writer.upsert(CollectionSource.GOV24, "A100", draft.toBuilder().supportConditions(Map.of("JA0102", "Y")).build());
        assertThat(conditions("A100")).containsExactlyInAnyOrderEntriesOf(Map.of("JA0102", "Y"));

        writer.upsert(CollectionSource.GOV24, "A100", draft.toBuilder().supportConditions(null).build());
        assertThat(conditions("A100")).containsExactlyInAnyOrderEntriesOf(Map.of("JA0102", "Y"));

        writer.upsert(CollectionSource.GOV24, "A100", draft.toBuilder().supportConditions(Map.of()).build());
        assertThat(conditions("A100")).isEmpty();
    }

    @Test
    void 다른_원천에서_정책명과_기관이_같은_정책이_오면_새로_넣지_않고_먼저_들어온_정책에_합친다() {
        assertThat(writer.upsert(CollectionSource.GOV24, "A100", draft("청년 월세 지원", "만 19~34세", null)))
                .isEqualTo(Result.CREATED);
        long policyId = (Long) policy("GOV24", "A100").get("ID");
        PolicyDraft sameFromBokjiro = draft("청년월세 지원", "만 19세~34세 무주택 청년", null).toBuilder()
                .organization("국토교통부 주거복지정책과")
                .build();

        assertThat(writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "WLF1", sameFromBokjiro)).isEqualTo(Result.MERGED);
        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "Y1", draft("청년 월세 지원", "만 19~34세", null)))
                .isEqualTo(Result.MERGED);

        assertThat(policyCount()).isEqualTo(1);
        assertThat(mergedSources(policyId)).containsExactlyInAnyOrder("BOKJIRO_CENTRAL:WLF1", "YOUTH_CENTER:Y1");
        // 합친 원천은 정책 내용을 바꾸지 않는다
        assertThat(policy("GOV24", "A100").get("TARGET_TEXT")).isEqualTo("만 19~34세");

        // 다시 수집하면 합쳐 둔 정책을 찾고, 합친 원천의 내용이 바뀌어도 정책은 그대로다
        assertThat(writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "WLF1",
                sameFromBokjiro.toBuilder().targetText("만 19~39세").build())).isEqualTo(Result.UNCHANGED);
        assertThat(policyCount()).isEqualTo(1);
        assertThat(policy("GOV24", "A100").get("TARGET_TEXT")).isEqualTo("만 19~34세");
    }

    @Test
    void 지역이_다르거나_같은_원천끼리면_합치지_않고_후보가_둘이면_합치지_않는다() {
        PolicyDraft mapo = draft("청년 월세 지원", "만 19~34세", null).toBuilder().organization("서울특별시 마포구").build();
        writer.upsert(CollectionSource.BOKJIRO_LOCAL, "L1", mapo);

        // 지역이 다르면 다른 정책
        assertThat(writer.upsert(CollectionSource.GOV24, "A100", mapo.toBuilder().organization("서울특별시 강남구").build()))
                .isEqualTo(Result.CREATED);
        // 같은 원천이 따로 둔 정책은 이름·기관이 같아도 합치지 않는다
        assertThat(writer.upsert(CollectionSource.BOKJIRO_LOCAL, "L2", mapo)).isEqualTo(Result.CREATED);
        // 그래서 마포구 '청년 월세 지원' 후보가 L1·L2 둘이면 어느 쪽인지 모르므로 합치지 않는다
        assertThat(writer.upsert(CollectionSource.GOV24, "A200", mapo)).isEqualTo(Result.CREATED);

        assertThat(policyCount()).isEqualTo(4);
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM policy_merged_sources").query(Long.class).single()).isZero();
    }

    @Test
    void 정부24가_다른_원천의_정책에_합쳐지면_지원조건은_그_정책에_넣는다() {
        writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "WLF1", draft("청년 월세 지원", "만 19~34세", null));
        long policyId = (Long) policy("BOKJIRO_CENTRAL", "WLF1").get("ID");

        assertThat(writer.upsert(CollectionSource.GOV24, "A100", draft("청년 월세 지원", "만 19~34세", null).toBuilder()
                .supportConditions(Map.of("JA0101", "Y"))
                .build())).isEqualTo(Result.MERGED);

        assertThat(jdbcClient.sql("SELECT ja_code FROM policy_conditions_gov24 WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(String.class)
                .list()).containsExactly("JA0101");
    }

    @Test
    void 수집하면_다른_원천에_이미_있는_같은_정책에_합친다() {
        writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "WLF1", draft("청년 월세 지원", "만 19~34세", null));
        startRun();
        FakeAdapter adapter = new FakeAdapter();
        adapter.add("A100", draft("청년 월세 지원", "만 19~34세", null));
        adapter.add("B200", draft("청년 도약 계좌", "만 19~34세 근로 청년", null));

        executor.run(adapter, RUN_ID, RunMode.FULL, null);

        assertThat(run().get("STATUS")).isEqualTo("SUCCEEDED");
        assertThat(policyCount()).isEqualTo(2);
        assertThat(mergedSources((Long) policy("BOKJIRO_CENTRAL", "WLF1").get("ID"))).containsExactly("GOV24:A100");
    }

    @Test
    void 대상_지역_코드를_넣고_지역만_바뀌면_내용_변경_시각은_그대로_둔다() {
        PolicyDraft mapo = draft("청년 월세 지원", "만 19~34세", null).toBuilder()
                .organization("서울특별시 마포구")
                .regionCode("11")
                .build();
        assertThat(writer.upsert(CollectionSource.BOKJIRO_LOCAL, "L1", mapo)).isEqualTo(Result.CREATED);
        long policyId = (Long) policy("BOKJIRO_LOCAL", "L1").get("ID");
        assertThat(policy("BOKJIRO_LOCAL", "L1").get("REGION_CODE")).isEqualTo("11");
        assertThat(policyRepository.getById(policyId).getRegionCode()).isEqualTo("11");
        jdbcClient.sql("UPDATE policies SET updated_at = :old WHERE id = :id")
                .param("old", LocalDateTime.of(2026, 1, 1, 0, 0))
                .param("id", policyId)
                .update();

        // 원문은 그대로이고 지역만 다르게 뽑히면 지역만 고치고 updated_at('내용 변경' 알림 기준)은 그대로
        assertThat(writer.upsert(CollectionSource.BOKJIRO_LOCAL, "L1", mapo.toBuilder().regionCode("11440").build()))
                .isEqualTo(Result.UNCHANGED);
        assertThat(policy("BOKJIRO_LOCAL", "L1").get("REGION_CODE")).isEqualTo("11440");
        assertThat(writer.upsert(CollectionSource.BOKJIRO_LOCAL, "L1", mapo.toBuilder().regionCode(null).build()))
                .isEqualTo(Result.UNCHANGED);
        assertThat(policy("BOKJIRO_LOCAL", "L1").get("REGION_CODE")).isNull();
        assertThat(policy("BOKJIRO_LOCAL", "L1").get("UPDATED_AT").toString()).startsWith("2026-01-01 00:00");
    }

    @Test
    void 대상_지역_전체를_넣고_그것만_바뀌면_내용_변경_시각은_그대로_둔다() {
        PolicyDraft gwangju = draft("청년 월세 지원", "만 19~34세", null).toBuilder()
                .region(new PolicyRegions.Target("12", null))
                .build();
        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "Y1", gwangju)).isEqualTo(Result.CREATED);
        long policyId = (Long) policy("YOUTH_CENTER", "Y1").get("ID");
        assertThat(policyRepository.getById(policyId).getRegionCodes()).isNull();
        jdbcClient.sql("UPDATE policies SET updated_at = :old WHERE id = :id")
                .param("old", LocalDateTime.of(2026, 1, 1, 0, 0))
                .param("id", policyId)
                .update();

        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "Y1", gwangju.toBuilder()
                .region(new PolicyRegions.Target("12", "12210,12240"))
                .build())).isEqualTo(Result.UNCHANGED);

        assertThat(policyRepository.getById(policyId).getRegionCode()).isEqualTo("12");
        assertThat(policyRepository.getById(policyId).getRegionCodes()).isEqualTo("12210,12240");
        assertThat(policy("YOUTH_CENTER", "Y1").get("UPDATED_AT").toString()).startsWith("2026-01-01 00:00");
    }

    @Test
    void 합친_원천은_대상_지역을_바꾸지_않는다() {
        writer.upsert(CollectionSource.GOV24, "A100", draft("청년 월세 지원", "만 19~34세", null));

        assertThat(writer.upsert(CollectionSource.YOUTH_CENTER, "Y1", draft("청년 월세 지원", "만 19~34세", null).toBuilder()
                .regionCode("11440")
                .build())).isEqualTo(Result.MERGED);

        assertThat(policy("GOV24", "A100").get("REGION_CODE")).isNull();
    }

    @Test
    void 수집하면_원문을_쌓고_정규화한_정책을_넣는다() {
        startRun();
        FakeAdapter adapter = new FakeAdapter();
        adapter.add("A100", draft("청년 월세 지원", "만 19~34세", null).toBuilder()
                .sourceCategory("주거·자립")
                .supportContent("월 최대 20만 원")
                .build());
        adapter.add("B200", draft("청년 도약 계좌", "만 19~34세 근로 청년", null));

        executor.run(adapter, RUN_ID, RunMode.FULL, null);

        Map<String, Object> run = run();
        assertThat(run.get("STATUS")).isEqualTo("SUCCEEDED");
        assertThat(jdbcClient.sql("SELECT running_run_id FROM collection_sources WHERE source = 'GOV24'")
                .query(String.class).optional()).isEmpty();
        assertThat(run.get("FETCHED_COUNT")).isEqualTo(2);
        assertThat(run.get("STORED_COUNT")).isEqualTo(2);
        assertThat(policy("GOV24", "A100").get("NAME")).isEqualTo("청년 월세 지원");
        assertThat(policy("GOV24", "A100").get("CATEGORY")).isEqualTo("HOUSING");
        assertThat(policy("GOV24", "A100").get("AMOUNT_VALUE")).isEqualTo(200_000L);
        assertThat(policy("GOV24", "B200").get("NAME")).isEqualTo("청년 도약 계좌");
    }

    /** 규칙 파일은 정책이 새로 생기거나 원문이 바뀌었을 때만 다시 맞춘다. */
    @Test
    void 정책이_바뀐_수집만_끝났다고_알린다() {
        FakeAdapter adapter = new FakeAdapter();
        adapter.add("A100", draft("청년 월세 지원", "만 19~34세", null));
        startRun();
        executor.run(adapter, RUN_ID, RunMode.FULL, null);
        assertThat(events.stream(PoliciesCollectedEvent.class)).containsExactly(new PoliciesCollectedEvent(CollectionSource.GOV24));

        startRun(RUN_ID + "_2");
        executor.run(adapter, RUN_ID + "_2", RunMode.FULL, null);
        FakeAdapter failing = new FakeAdapter();
        failing.failure = new SourceKeyException("인증키 오류");
        startRun(RUN_ID + "_3");
        executor.run(failing, RUN_ID + "_3", RunMode.FULL, null);

        assertThat(events.stream(PoliciesCollectedEvent.class)).as("바뀐 것이 없거나 실패한 수집은 알리지 않는다").hasSize(1);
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
    void 하나도_정책으로_만들지_못하면_응답_형식이_바뀐_것으로_보고_수집을_멈추고_경보를_남긴다() {
        startRun();
        FakeAdapter adapter = new FakeAdapter();
        adapter.addBroken("A100");
        adapter.add("B200", null);
        executor.run(adapter, RUN_ID, RunMode.FULL, null);

        Map<String, Object> run = run();
        assertThat(run.get("STATUS")).isEqualTo("FAILED");
        assertThat((String) run.get("ERROR_MESSAGE")).contains("SourceFormatException", "하나도 정책으로 바꾸지 못했어요");
        assertThat(sourceStatus()).isEqualTo("STOPPED");
        assertThat(jdbcClient.sql("SELECT running_run_id FROM collection_sources WHERE source = 'GOV24'")
                .query(String.class).optional()).isEmpty();
        assertThat(alerts("COLLECTION_STOPPED")).singleElement().satisfies(alert -> {
            assertThat(alert.get("ACTOR")).isEqualTo("system:collection");
            assertThat(alert.get("TARGET_ID")).isEqualTo("GOV24");
            assertThat((String) alert.get("DETAIL")).contains("수동 수집", RUN_ID);
        });
    }

    @Test
    void 원천이_인증키를_받지_않으면_실패로_두고_경보를_남긴다() {
        startRun();
        FakeAdapter adapter = new FakeAdapter();
        adapter.failure = new SourceKeyException("공공데이터포털 오류 31 DEADLINE_HAS_EXPIRED_ERROR");
        executor.run(adapter, RUN_ID, RunMode.FULL, null);

        assertThat(run().get("STATUS")).isEqualTo("FAILED");
        assertThat(sourceStatus()).isEqualTo("STALE");
        assertThat(alerts("COLLECTION_KEY_ALERT")).singleElement()
                .satisfies(alert -> assertThat((String) alert.get("DETAIL")).contains("DEADLINE_HAS_EXPIRED_ERROR"));
    }

    @Test
    void 멈춘_원천은_다른_이유로_실패하면_그대로_멈춰_있고_수동_수집이_성공하면_다시_OK가_된다() {
        jdbcClient.sql("UPDATE collection_sources SET source_status = 'STOPPED' WHERE source = 'GOV24'").update();
        startRun();
        FakeAdapter failing = new FakeAdapter();
        failing.failure = new IllegalStateException("Connection reset");
        executor.run(failing, RUN_ID, RunMode.FULL, null);
        assertThat(sourceStatus()).isEqualTo("STOPPED");

        startRun(RUN_ID + "_2");
        FakeAdapter adapter = new FakeAdapter();
        adapter.add("A100", draft("청년 월세 지원", "만 19~34세", null));
        executor.run(adapter, RUN_ID + "_2", RunMode.FULL, null);
        assertThat(sourceStatus()).isEqualTo("OK");
        assertThat(alerts("COLLECTION_STOPPED")).isEmpty();
    }

    @Test
    void 인증키_만료가_30일_이내로_남은_원천을_만료일별로_묶어_경보한다() {
        LocalDate today = LocalDate.now(clock);
        CollectionKeyMonitor monitor = new CollectionKeyMonitor(List.of(
                keyed(CollectionSource.GOV24, today.plusDays(10)),
                keyed(CollectionSource.KOSAF, today.plusDays(10)),
                keyed(CollectionSource.YOUTH_CENTER, today.plusDays(31)),
                keyed(CollectionSource.BOKJIRO_LOCAL, today.minusDays(1))), alerts, clock);

        monitor.checkExpiry();

        assertThat(alerts("COLLECTION_KEY_ALERT")).extracting(alert -> alert.get("TARGET_ID"))
                .containsExactly("BOKJIRO_LOCAL", "GOV24,KOSAF");
        assertThat(alerts("COLLECTION_KEY_ALERT")).extracting(alert -> (String) alert.get("DETAIL"))
                .satisfiesExactly(
                        detail -> assertThat(detail).contains("2026-12-16에 만료됐어요"),
                        detail -> assertThat(detail).contains("2026-12-27에 만료돼요(D-10)"));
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
        startRun(RUN_ID);
    }

    private void startRun(String runId) {
        jdbcClient.sql("""
                        INSERT INTO collection_runs (run_id, source, run_mode, status, requested_by, started_at)
                        VALUES (:runId, 'GOV24', 'FULL', 'RUNNING', 'op', :startedAt)
                        """)
                .param("runId", runId)
                .param("startedAt", NOW)
                .update();
        jdbcClient.sql("UPDATE collection_sources SET running_run_id = :runId WHERE source = 'GOV24'")
                .param("runId", runId)
                .update();
    }

    private String sourceStatus() {
        return jdbcClient.sql("SELECT source_status FROM collection_sources WHERE source = 'GOV24'").query(String.class).single();
    }

    private List<Map<String, Object>> alerts(String action) {
        return jdbcClient.sql("SELECT * FROM audit_logs WHERE action = :action ORDER BY id")
                .param("action", action)
                .query().listOfRows();
    }

    private Map<String, String> conditions(String sourcePolicyId) {
        return jdbcClient.sql("""
                        SELECT c.ja_code, c.condition_value FROM policy_conditions_gov24 c JOIN policies p ON p.id = c.policy_id
                         WHERE p.source = 'GOV24' AND p.source_policy_id = :sourcePolicyId
                        """)
                .param("sourcePolicyId", sourcePolicyId)
                .query((rs, rowNum) -> Map.entry(rs.getString("ja_code"), rs.getString("condition_value")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** 인증키 만료일만 있는 켜진 원천. */
    private static PolicySourceAdapter keyed(CollectionSource source, LocalDate expiresOn) {
        return new PolicySourceAdapter() {
            @Override
            public CollectionSource source() {
                return source;
            }

            @Override
            public LocalDate keyExpiresOn() {
                return expiresOn;
            }

            @Override
            public void healthCheck() {
            }

            @Override
            public List<RawPolicy> fetch(RunMode mode, LocalDate since) {
                return List.of();
            }
        };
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

    private long policyCount() {
        return jdbcClient.sql("SELECT COUNT(*) FROM policies").query(Long.class).single();
    }

    private List<String> mergedSources(long policyId) {
        return jdbcClient.sql("SELECT source, source_policy_id FROM policy_merged_sources WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query((rs, rowNum) -> rs.getString("source") + ":" + rs.getString("source_policy_id"))
                .list();
    }

    /** 정부24 흉내: 응답 글이 'broken'이면 정규화에서 예외. */
    private static class FakeAdapter implements PolicySourceAdapter {

        private final List<RawPolicy> payloads = new ArrayList<>();
        private final Map<String, PolicyDraft> drafts = new HashMap<>();
        RuntimeException failure;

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
            if (failure != null) {
                throw failure;
            }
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
