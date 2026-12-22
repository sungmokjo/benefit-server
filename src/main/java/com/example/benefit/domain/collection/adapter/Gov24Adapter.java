package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceTexts.first;
import static com.example.benefit.domain.collection.adapter.SourceTexts.join;
import static com.example.benefit.domain.collection.adapter.SourceTexts.labeled;
import static com.example.benefit.domain.collection.adapter.SourceTexts.text;

import com.example.benefit.domain.collection.adapter.SourceTexts.ApplyPeriod;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.collection.service.RawPolicy;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 정부24 공공서비스(혜택) 정보(공공데이터포털 15113968). 목록·상세·지원조건 세 API를 서비스ID로 묶어 한 응답으로 쌓는다.
 * FULL(또는 since가 없으면)은 세 API를 통째로 받는다(1,000건씩 약 33회).
 * INCREMENTAL은 since 3일 전부터 수정된 목록만 받아 그 서비스의 상세·지원조건을 받는다(원천 수정이 다음 날 API에 반영돼 여유를 둔다).
 * 개발계정 한도 10,000회/일.
 */
@Slf4j
public class Gov24Adapter extends AbstractOdcloudAdapter {

    public static final int DEFAULT_DAILY_LIMIT = 10_000;

    static final String LIST = "/gov24/v3/serviceList";
    static final String DETAIL = "/gov24/v3/serviceDetail";
    static final String CONDITIONS = "/gov24/v3/supportConditions";
    static final int LOOKBACK_DAYS = 3;
    /** 바뀐 서비스가 이보다 많으면 상세·지원조건을 한 건씩(2회씩)이 아니라 통째로(약 22회) 받는다 */
    static final int PER_ITEM_LIMIT = 100;

    private static final String ID = "서비스ID";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    public Gov24Adapter(SourceSettings settings, SourceHttp http, JsonMapper jsonMapper, Clock clock) {
        super(settings, http, jsonMapper, clock);
    }

    @Override
    public CollectionSource source() {
        return CollectionSource.GOV24;
    }

    @Override
    public void healthCheck() {
        checkPage(LIST);
    }

    @Override
    public void fetch(RunMode mode, LocalDate since, Consumer<RawPolicy> sink) {
        if (mode == RunMode.FULL || since == null) {
            fetchAll(sink);
        } else {
            fetchChanged(since.minusDays(LOOKBACK_DAYS), sink);
        }
    }

    private void fetchAll(Consumer<RawPolicy> sink) {
        Map<String, Map<String, Object>> details = new HashMap<>();
        pages(DETAIL, Map.of(), settings.pageSize(), record -> put(details, record, record));
        Map<String, Map<String, Object>> conditions = new HashMap<>();
        pages(CONDITIONS, Map.of(), settings.pageSize(), record -> put(conditions, record, conditions(record)));
        int[] withId = {0};
        int listed = pages(LIST, Map.of(), settings.pageSize(), record -> {
            if (emit(record, details.remove(id(record)), conditions.remove(id(record)), sink)) {
                withId[0]++;
            }
        });
        requireIds(listed, withId[0], ID);
        log.info("GOV24 full fetch: listed={}, details without list={}", listed, details.size());
    }

    private void fetchChanged(LocalDate from, Consumer<RawPolicy> sink) {
        List<Map<String, Object>> changed = new ArrayList<>();
        pages(LIST, Map.of("cond[수정일시::GTE]", from.format(DAY) + "000000"), settings.pageSize(), changed::add);
        requireIds(changed.size(), changed.stream().filter(record -> id(record) != null).count(), ID);
        if (changed.size() <= PER_ITEM_LIMIT) {
            for (Map<String, Object> record : changed) {
                String id = id(record);
                if (id != null) {
                    Map<String, String> byId = Map.of("cond[서비스ID::EQ]", id);
                    emit(record, firstMatch(DETAIL, byId), conditions(firstMatch(CONDITIONS, byId)), sink);
                }
            }
            return;
        }
        Set<String> ids = new HashSet<>();
        changed.forEach(record -> ids.add(id(record)));
        Map<String, Map<String, Object>> details = new HashMap<>();
        pages(DETAIL, Map.of(), settings.pageSize(), record -> {
            if (ids.contains(id(record))) {
                put(details, record, record);
            }
        });
        Map<String, Map<String, Object>> conditions = new HashMap<>();
        pages(CONDITIONS, Map.of(), settings.pageSize(), record -> {
            if (ids.contains(id(record))) {
                put(conditions, record, conditions(record));
            }
        });
        changed.forEach(record -> emit(record, details.get(id(record)), conditions.get(id(record)), sink));
    }

    /** @return 서비스ID가 있어 넘겼으면 true */
    private boolean emit(Map<String, Object> list, Map<String, Object> detail, Map<String, Object> conditions,
                         Consumer<RawPolicy> sink) {
        String id = id(list);
        if (id == null) {
            return false;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("list", SourceTexts.without(list, "조회수"));
        payload.put("detail", detail);
        payload.put("conditions", conditions);
        sink.accept(raw(id, payload));
        return true;
    }

    /** 지원조건은 해당하는 것(Y)과 나이(JA0110·JA0111)만 남긴다. policy_raw에 쌓고, normalize가 정부24 지원조건(policy_conditions_gov24)으로 넘긴다. */
    private static Map<String, Object> conditions(Map<String, Object> record) {
        if (record == null) {
            return null;
        }
        Map<String, Object> kept = new LinkedHashMap<>();
        record.forEach((key, value) -> {
            if (key.startsWith("JA") && ("Y".equals(value) || value instanceof Number)) {
                kept.put(key, value);
            }
        });
        return kept;
    }

    private static void put(Map<String, Map<String, Object>> byId, Map<String, Object> record, Map<String, Object> value) {
        String id = id(record);
        if (id != null) {
            byId.put(id, value);
        }
    }

    private static String id(Map<String, Object> record) {
        return text(record, ID);
    }

    @Override
    public Optional<PolicyDraft> normalize(RawPolicy raw) {
        Map<String, Object> payload = payload(raw);
        Map<String, Object> list = SourceTexts.map(payload.get("list"));
        Map<String, Object> detail = SourceTexts.map(payload.get("detail"));
        String name = first(text(detail, "서비스명"), text(list, "서비스명"));
        if (name == null) {
            return Optional.empty();
        }
        ApplyPeriod period = period(first(text(detail, "신청기한유형"), text(list, "신청기한유형")),
                first(text(detail, "신청기한"), text(list, "신청기한")));
        String organization = first(text(detail, "소관기관명"), text(list, "소관기관명"));
        return Optional.of(PolicyDraft.builder()
                .name(name)
                .organization(organization)
                .regions(regions(organization, first(text(detail, "소관기관유형"), text(list, "소관기관유형"))))
                .policyType(SourceTexts.policyType(first(text(detail, "지원유형"), text(list, "지원유형"))))
                .sourceCategory(text(list, "서비스분야"))
                .applyStartAt(period.start())
                .applyEndAt(period.end())
                .applyAlwaysOpen(period.alwaysOpen())
                .applyPeriodText(period.text())
                .applyPlaceText(first(text(detail, "접수기관명"), text(list, "접수기관")))
                .applyMethodText(first(text(detail, "신청방법"), text(list, "신청방법")))
                .applyUrl(SourceTexts.url(text(detail, "온라인신청사이트URL")))
                .sourceUrl(SourceTexts.url(text(list, "상세조회URL")))
                .targetText(first(text(detail, "지원대상"), text(list, "지원대상")))
                .selectionCriteria(first(text(detail, "선정기준"), text(list, "선정기준")))
                .supportContent(first(text(detail, "지원내용"), text(list, "지원내용")))
                .contactText(first(text(detail, "문의처"), join(" ", text(list, "부서명"), text(list, "전화문의"))))
                .lawBasis(join("\n", text(detail, "법령"), text(detail, "자치법규"), text(detail, "행정규칙")))
                .documentsText(join("\n\n", text(detail, "구비서류"),
                        labeled("담당 공무원이 확인하는 서류", text(detail, "공무원확인구비서류")),
                        labeled("본인 확인이 필요한 서류", text(detail, "본인확인필요구비서류"))))
                .sourceModifiedAt(Optional.ofNullable(SourceTexts.dateTime(text(list, "수정일시")))
                        .orElseGet(() -> SourceTexts.dateTime(text(detail, "수정일시"))))
                .supportConditions(supportConditions(payload.get("conditions")))
                .build());
    }

    /**
     * 대상 지역: 소관기관이 지자체('서울특별시 마포구', '서울특별시교육청')면 그 지역, 그 밖의 기관(부처·공공기관)이면 전국.
     * 소관기관 유형이 지방자치단체·교육청인데 기관명에서 지역을 못 찾았거나 소관기관이 없으면 null(모름).
     */
    static List<PolicyRegions.Region> regions(String organization, String organizationType) {
        PolicyRegions.Region region = PolicyRegions.ofOrganization(organization);
        if (region != null) {
            return List.of(region);
        }
        boolean local = organizationType != null
                && (organizationType.contains("지방") || organizationType.contains("지자체") || organizationType.contains("교육"));
        return organization == null || local ? null : PolicyRegions.NATIONWIDE;
    }

    /** 정부24 지원조건(JA 코드 → 'Y' 또는 나이). 지원조건 응답이 없었으면 빈 맵(그 정책의 지원조건 행을 비운다). */
    static Map<String, String> supportConditions(Object conditions) {
        Map<String, String> codes = new TreeMap<>();
        Map<String, Object> record = SourceTexts.map(conditions);
        if (record != null) {
            record.forEach((code, value) -> {
                String condition = value instanceof Number number
                        ? new BigDecimal(number.toString()).stripTrailingZeros().toPlainString()
                        : text(value);
                if (code.startsWith("JA") && code.length() <= 10 && condition != null && condition.length() <= 20) {
                    codes.put(code, condition);
                }
            });
        }
        return codes;
    }

    /** 신청기한유형: 상시신청 / 기간설정 / 직접입력 / 접수기관별상이. */
    static ApplyPeriod period(String type, String text) {
        if (type != null && type.contains("상시")) {
            return ApplyPeriod.ALWAYS;
        }
        ApplyPeriod period = SourceTexts.applyPeriod(text);
        if (period.equals(ApplyPeriod.NONE) && type != null && type.contains("상이")) {
            return ApplyPeriod.textOnly("접수기관별 상이");
        }
        return period;
    }
}
