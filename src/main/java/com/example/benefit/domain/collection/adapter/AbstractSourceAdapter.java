package com.example.benefit.domain.collection.adapter;

import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicySourceAdapter;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 원천 어댑터 공통: 인증키가 있어야 켜지고, 하루 호출 한도 안에서 GET하고, 응답을 원천 정책 ID별 JSON(키 정렬)으로 쌓는다.
 * 쌓은 JSON은 normalize가 다시 읽어 정책 정규화본을 만든다.
 */
abstract class AbstractSourceAdapter implements PolicySourceAdapter {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    protected final SourceSettings settings;
    protected final SourceHttp http;
    protected final JsonMapper jsonMapper;
    protected final Clock clock;
    protected final DailyCallBudget budget;

    protected AbstractSourceAdapter(SourceSettings settings, SourceHttp http, JsonMapper jsonMapper, Clock clock) {
        this.settings = settings;
        this.http = http;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
        this.budget = new DailyCallBudget(settings.dailyCallLimit(), clock);
    }

    @Override
    public boolean enabled() {
        return settings.key().present();
    }

    @Override
    public LocalDate keyExpiresOn() {
        return settings.keyExpiresOn();
    }

    @Override
    public final List<RawPolicy> fetch(RunMode mode, LocalDate since) {
        List<RawPolicy> all = new ArrayList<>();
        fetch(mode, since, all::add);
        return all;
    }

    @Override
    public abstract void fetch(RunMode mode, LocalDate since, Consumer<RawPolicy> sink);

    /** 하루 한도 안에서 GET. 한도를 다 썼으면 CallLimitExceededException. */
    protected byte[] get(URI uri, Map<String, String> headers) {
        if (!budget.tryTake()) {
            throw new CallLimitExceededException(source() + " 하루 호출 한도(" + budget.limit() + "회)를 다 썼어요");
        }
        return http.get(uri, headers, settings.key());
    }

    /** 기본 주소 + path + 쿼리. 이름(한글·대괄호)과 값(인증키의 +, /, = 포함)을 한 번만 인코딩한다. */
    protected URI uri(String path, Map<String, String> params) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(settings.baseUrl() + path);
        Map<String, String> values = new HashMap<>();
        int index = 0;
        for (Map.Entry<String, String> param : params.entrySet()) {
            String variable = "v" + index++;
            builder.queryParam(param.getKey(), "{" + variable + "}");
            values.put(variable, param.getValue());
        }
        return builder.encode().buildAndExpand(values).toUri();
    }

    /** 목록이 비지 않았는데 원천 정책 ID가 하나도 없으면 응답 형식이 바뀐 것으로 본다(DAT-01: 응답 스키마 변경 감지). */
    protected void requireIds(long listed, long withId, String idField) {
        if (listed > 0 && withId == 0) {
            throw new SourceFormatException(source() + " 목록 " + listed + "건에 " + idField + "가 하나도 없어요(응답 형식 변경 의심)");
        }
    }

    protected Map<String, Object> readJson(byte[] body) {
        try {
            Map<String, Object> json = jsonMapper.readValue(body, MAP);
            if (json == null) {
                throw new SourceApiException(source() + " 응답이 비어 있어요");
            }
            return json;
        } catch (JacksonException e) {
            throw new SourceApiException(settings.key().scrub(source() + " JSON 응답을 읽지 못했어요: "
                    + SourceHttp.preview(new String(body, StandardCharsets.UTF_8))));
        }
    }

    protected XmlMaps.Document readXml(byte[] body) {
        try {
            return XmlMaps.parse(body);
        } catch (IllegalArgumentException e) {
            throw new SourceApiException(settings.key().scrub(source() + " " + e.getMessage()));
        }
    }

    /** 원천 정책 하나를 키 정렬 JSON으로(같은 내용이면 같은 글이 되어 policy_raw 해시가 같다). */
    protected RawPolicy raw(String sourceId, Map<String, Object> payload) {
        return new RawPolicy(sourceId, jsonMapper.writeValueAsString(SourceTexts.sorted(payload)));
    }

    protected Map<String, Object> payload(RawPolicy raw) {
        return jsonMapper.readValue(raw.payload(), MAP);
    }
}
