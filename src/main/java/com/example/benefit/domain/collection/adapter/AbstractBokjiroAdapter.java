package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceTexts.text;

import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.collection.service.SourceKeyException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 복지로 복지서비스 정보(apis.data.go.kr, XML) 공통. 인증키는 주소(serviceKey)에 실린다.
 * 목록은 한 번에 받고, 상세는 하루 호출 한도 안에서 한 번도 못 쌓은 서비스 → 원천이 고친 서비스(날짜를 주는 원천만) →
 * 나머지(날마다 시작점을 옮겨 돌아가며) 순서로 조회한다. 한도에 닿으면 거기서 멈추고 남은 건 다음 수집으로 넘긴다
 * (DAT-01 예외 처리: 일일 한도 초과 시 다음 주기로 이월). 같은 날 수동 수집을 한 번 더 할 수 있게 목록·상태 확인 몫은 남긴다.
 * 그래서 FULL과 INCREMENTAL이 같다(since는 쓰지 않는다).
 */
@Slf4j
abstract class AbstractBokjiroAdapter extends AbstractSourceAdapter {

    public static final int DEFAULT_PAGE_SIZE = 500;

    private static final String GATEWAY_ERROR_ROOT = "OpenAPI_ServiceResponse";
    private static final long LIMIT_EXCEEDED = 22;
    /** 공공데이터포털 인증 오류: 20 접근 거부, 30 등록되지 않은 인증키, 31 활용 기간 만료 */
    private static final Set<Long> KEY_REJECTED = Set.of(20L, 30L, 31L);
    private static final int MAX_PAGES = 100;
    /** 상태 확인(최대 3회 재시도) 몫 */
    private static final int HEALTH_CHECK_RESERVE = 3;

    private final CollectedHistory history;

    protected AbstractBokjiroAdapter(SourceSettings settings, SourceHttp http, JsonMapper jsonMapper, Clock clock,
                                     CollectedHistory history) {
        super(settings, http, jsonMapper, clock);
        this.history = history;
    }

    protected abstract String listPath();

    protected abstract Map<String, String> listParams();

    protected abstract String detailPath();

    protected abstract Map<String, String> detailParams(String serviceId);

    /** 원천이 목록에 밝힌 마지막 수정일. 주지 않는 원천은 null. */
    protected LocalDate modifiedOn(Map<String, Object> listItem) {
        return null;
    }

    @Override
    public void healthCheck() {
        call(listPath(), listPage(1, 1));
    }

    @Override
    public void fetch(RunMode mode, LocalDate since, Consumer<RawPolicy> sink) {
        int before = budget.remaining();
        List<Map<String, Object>> items = listAll();
        int reserve = (before - budget.remaining()) + HEALTH_CHECK_RESERVE;
        List<Map<String, Object>> order = detailOrder(items, history.lastCollectedDates(source()));
        requireIds(items.size(), order.size(), "servId");
        int done = 0;
        int missing = 0;
        for (Map<String, Object> item : order) {
            if (budget.remaining() <= reserve) {
                break;
            }
            String serviceId = text(item, "servId");
            Map<String, Object> detail;
            try {
                detail = detail(serviceId);
            } catch (CallLimitExceededException e) {
                log.info("{}: 원천이 호출 한도 초과로 응답했어요({})", source(), e.getMessage());
                break;
            }
            done++;
            if (detail == null) {
                missing++;
                continue;
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("list", SourceTexts.without(item, "inqNum"));
            payload.put("detail", SourceTexts.without(detail, "resultCode", "resultMessage", "inqNum"));
            sink.accept(raw(serviceId, payload));
        }
        if (done > 0 && done == missing) {
            throw new SourceApiException(source() + " 상세를 " + done + "건 조회했는데 하나도 받지 못했어요");
        }
        log.info("{}: listed={}, details={}, missing={}, carried over={}", source(), order.size(), done - missing, missing,
                order.size() - done);
    }

    /** 상세 조회 순서: 한 번도 못 쌓은 것 → 원천이 고친 것 → 나머지(ID순, 날마다 한도만큼 시작점을 옮긴다). */
    List<Map<String, Object>> detailOrder(List<Map<String, Object>> items, Map<String, LocalDate> lastCollected) {
        List<Map<String, Object>> fresh = new ArrayList<>();
        List<Map<String, Object>> changed = new ArrayList<>();
        List<Map<String, Object>> rest = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Map<String, Object> item : items) {
            String serviceId = text(item, "servId");
            if (serviceId == null || !seen.add(serviceId)) {
                continue;
            }
            LocalDate collected = lastCollected.get(serviceId);
            LocalDate modified = modifiedOn(item);
            if (collected == null) {
                fresh.add(item);
            } else if (modified != null && modified.isAfter(collected)) {
                changed.add(item);
            } else {
                rest.add(item);
            }
        }
        rest.sort(Comparator.comparing(item -> text(item, "servId")));
        if (!rest.isEmpty()) {
            long day = LocalDate.now(clock).toEpochDay();
            Collections.rotate(rest, -Math.floorMod(day * budget.limit(), rest.size()));
        }
        List<Map<String, Object>> order = new ArrayList<>(fresh);
        order.addAll(changed);
        order.addAll(rest);
        return order;
    }

    /** 반복 항목(문의처·법령·서식 목록)을 줄마다 '이름 내용'으로. 없으면 null. */
    static String entries(Object repeated, String nameKey, String valueKey) {
        List<String> lines = new ArrayList<>();
        for (Map<String, Object> entry : XmlMaps.list(repeated)) {
            String name = text(entry, nameKey);
            String value = valueKey == null ? null : text(entry, valueKey);
            String line = name == null ? value : value == null || value.equals(name) ? name : name + " " + value;
            if (line != null) {
                lines.add(line);
            }
        }
        return SourceTexts.join("\n", lines.toArray(String[]::new));
    }

    private List<Map<String, Object>> listAll() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            Map<String, Object> body = call(listPath(), listPage(page, settings.pageSize()));
            List<Map<String, Object>> pageItems = XmlMaps.list(body.get("servList"));
            items.addAll(pageItems);
            long total = SourceTexts.number(body.get("totalCount"));
            if (page == 1 && pageItems.isEmpty() && total > 0) {
                throw new SourceFormatException(source() + " 목록이 " + total + "건이라는데 servList가 비었어요(응답 형식 변경 의심)");
            }
            if (pageItems.isEmpty() || (total >= 0 && items.size() >= total)) {
                break;
            }
        }
        return items;
    }

    /** 상세. 원천이 결과 코드로 없다고 하면 null(목록과 상세 사이에 내려간 서비스). */
    private Map<String, Object> detail(String serviceId) {
        try {
            return call(detailPath(), detailParams(serviceId));
        } catch (SourceResultException e) {
            log.warn("{}: 상세 {}를 받지 못했어요: {}", source(), serviceId, e.getMessage());
            return null;
        }
    }

    private Map<String, String> listPage(int pageNo, int numOfRows) {
        Map<String, String> params = new LinkedHashMap<>(listParams());
        params.put("pageNo", String.valueOf(pageNo));
        params.put("numOfRows", String.valueOf(numOfRows));
        return params;
    }

    /** 공공데이터포털 공통 오류(인증·한도 등, OpenAPI_ServiceResponse)와 응답의 결과 코드를 확인한다. */
    private Map<String, Object> call(String path, Map<String, String> params) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("serviceKey", settings.key().value());
        query.putAll(params);
        XmlMaps.Document document = readXml(get(uri(path, query), Map.of()));
        if (GATEWAY_ERROR_ROOT.equals(document.root())) {
            Map<String, Object> header = SourceTexts.map(document.content().get("cmmMsgHeader"));
            String code = text(header, "returnReasonCode");
            String message = settings.key().scrub("공공데이터포털 오류 " + code + " " + text(header, "returnAuthMsg")
                    + " (" + text(header, "errMsg") + ")");
            if (SourceTexts.number(code) == LIMIT_EXCEEDED) {
                throw new CallLimitExceededException(message);
            }
            if (KEY_REJECTED.contains(SourceTexts.number(code))) {
                throw new SourceKeyException(message);
            }
            throw new SourceApiException(message);
        }
        String resultCode = text(document.content(), "resultCode");
        if (resultCode != null && SourceTexts.number(resultCode) != 0) {
            throw new SourceResultException(settings.key().scrub(source() + " " + path + " 결과 코드 " + resultCode + " "
                    + text(document.content(), "resultMessage")));
        }
        return document.content();
    }
}
