package com.example.benefit.domain.collection.adapter;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import tools.jackson.databind.json.JsonMapper;

/**
 * api.odcloud.kr(공공데이터포털 자동 변환 API) 원천 공통: 정부24·한국장학재단.
 * 인증키는 주소가 아니라 Authorization 헤더(Infuser + Decoding 키)에 싣는다.
 * 응답은 {page, perPage, totalCount, currentCount, matchCount, data[]}. 쪽 크기가 너무 크면(3,000 이상) data 없이 200이 와서
 * data가 없는 응답은 오류로 본다.
 */
abstract class AbstractOdcloudAdapter extends AbstractSourceAdapter {

    public static final String DEFAULT_BASE_URL = "https://api.odcloud.kr/api";
    public static final int DEFAULT_PAGE_SIZE = 1000;
    private static final int MAX_PAGES = 1000;

    protected AbstractOdcloudAdapter(SourceSettings settings, SourceHttp http, JsonMapper jsonMapper, Clock clock) {
        super(settings, http, jsonMapper, clock);
    }

    /**
     * 쪽마다 받아 넘긴다. 받은 건수가 전체(조건이 있으면 matchCount)에 닿거나 빈 쪽이 오면 끝.
     *
     * @return 받은 건수
     */
    protected int pages(String path, Map<String, String> conditions, int perPage, Consumer<Map<String, Object>> each) {
        int received = 0;
        for (int page = 1; page <= MAX_PAGES; page++) {
            Map<String, Object> body = page(path, conditions, page, perPage);
            List<Map<String, Object>> data = data(body, path);
            data.forEach(each);
            received += data.size();
            long total = SourceTexts.number(body.get(conditions.isEmpty() ? "totalCount" : "matchCount"));
            if (total < 0) {
                total = SourceTexts.number(body.get("totalCount"));
            }
            if (data.isEmpty() || (total >= 0 && received >= total)) {
                break;
            }
        }
        return received;
    }

    /** 상태 확인: 첫 쪽(1건)이 data와 함께 오는지. */
    protected void checkPage(String path) {
        data(page(path, Map.of(), 1, 1), path);
    }

    /** 조건에 맞는 첫 건. 없으면 null. */
    protected Map<String, Object> firstMatch(String path, Map<String, String> conditions) {
        List<Map<String, Object>> data = data(page(path, conditions, 1, 10), path);
        return data.isEmpty() ? null : data.getFirst();
    }

    protected Map<String, Object> page(String path, Map<String, String> conditions, int page, int perPage) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("page", String.valueOf(page));
        params.put("perPage", String.valueOf(perPage));
        params.put("returnType", "JSON");
        params.putAll(conditions);
        return readJson(get(uri(path, params), Map.of("Authorization", "Infuser " + settings.key().value())));
    }

    private List<Map<String, Object>> data(Map<String, Object> body, String path) {
        if (!(body.get("data") instanceof List<?> rows)) {
            throw new SourceApiException(settings.key().scrub(source() + " " + path + " 응답에 data가 없어요(code="
                    + body.get("code") + ", msg=" + body.get("msg") + ")"));
        }
        List<Map<String, Object>> records = new ArrayList<>(rows.size());
        for (Object row : rows) {
            Map<String, Object> record = SourceTexts.map(row);
            if (record != null) {
                records.add(record);
            }
        }
        return records;
    }
}
