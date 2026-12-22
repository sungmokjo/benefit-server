package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceTexts.first;
import static com.example.benefit.domain.collection.adapter.SourceTexts.join;
import static com.example.benefit.domain.collection.adapter.SourceTexts.labeled;
import static com.example.benefit.domain.collection.adapter.SourceTexts.text;
import static com.example.benefit.domain.collection.adapter.SourceTexts.url;

import com.example.benefit.domain.collection.adapter.SourceTexts.ApplyPeriod;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.collection.service.SourceKeyException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 온통청년 청년정책(www.youthcenter.go.kr, 공공데이터포털 15143273 연계). 인증키는 온통청년에서 따로 받는다.
 * 상세 API 없이 목록에 모든 필드가 있어 매번 전체를 쪽 나눔으로 받는다(바뀐 것만 policy_raw에 쌓인다).
 * 그래서 FULL과 INCREMENTAL이 같다.
 */
@Slf4j
public class YouthCenterAdapter extends AbstractSourceAdapter {

    public static final String DEFAULT_BASE_URL = "https://www.youthcenter.go.kr/go/ythip";
    public static final int DEFAULT_PAGE_SIZE = 100;
    public static final int DEFAULT_DAILY_LIMIT = 1000;

    static final String PATH = "/getPlcy";
    /** 신청기간구분코드: 0057001 특정기간 / 0057002 상시 / 0057003 마감 */
    private static final String ALWAYS_OPEN = "0057002";
    private static final String CLOSED = "0057003";
    private static final int MAX_PAGES = 1000;

    public YouthCenterAdapter(SourceSettings settings, SourceHttp http, JsonMapper jsonMapper, Clock clock) {
        super(settings, http, jsonMapper, clock);
    }

    @Override
    public CollectionSource source() {
        return CollectionSource.YOUTH_CENTER;
    }

    @Override
    public void healthCheck() {
        page(1, 1);
    }

    @Override
    public void fetch(RunMode mode, LocalDate since, Consumer<RawPolicy> sink) {
        int received = 0;
        int withId = 0;
        for (int pageNum = 1; pageNum <= MAX_PAGES; pageNum++) {
            Map<String, Object> result = page(pageNum, settings.pageSize());
            List<Map<String, Object>> policies = XmlMaps.list(result.get("youthPolicyList"));
            for (Map<String, Object> policy : policies) {
                String id = text(policy, "plcyNo");
                if (id != null) {
                    withId++;
                    sink.accept(raw(id, SourceTexts.without(policy, "inqCnt")));
                }
            }
            received += policies.size();
            Map<String, Object> paging = SourceTexts.map(result.get("pagging"));
            long total = SourceTexts.number(paging == null ? null : paging.get("totCount"));
            if (pageNum == 1 && policies.isEmpty() && total > 0) {
                throw new SourceFormatException("YOUTH_CENTER 목록이 " + total + "건이라는데 youthPolicyList가 비었어요(응답 형식 변경 의심)");
            }
            if (policies.isEmpty() || (total >= 0 && received >= total)) {
                break;
            }
        }
        requireIds(received, withId, "plcyNo");
        log.info("YOUTH_CENTER: listed={}", received);
    }

    private Map<String, Object> page(int pageNum, int pageSize) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("apiKeyNm", settings.key().value());
        params.put("pageNum", String.valueOf(pageNum));
        params.put("pageSize", String.valueOf(pageSize));
        params.put("rtnType", "json");
        Map<String, Object> body = readJson(get(uri(PATH, params), Map.of()));
        Map<String, Object> result = SourceTexts.map(body.get("result"));
        if (result == null) {
            String message = settings.key().scrub("온통청년 오류(resultCode=" + body.get("resultCode")
                    + ", resultMessage=" + body.get("resultMessage") + ")");
            long code = SourceTexts.number(body.get("resultCode"));
            if (code == 401 || code == 403) {
                throw new SourceKeyException(message);
            }
            throw new SourceApiException(message);
        }
        return result;
    }

    @Override
    public Optional<PolicyDraft> normalize(RawPolicy raw) {
        Map<String, Object> policy = payload(raw);
        String name = text(policy, "plcyNm");
        if (name == null) {
            return Optional.empty();
        }
        ApplyPeriod period = period(text(policy, "aplyPrdSeCd"), text(policy, "aplyYmd"), LocalDate.now(clock));
        String organization = first(text(policy, "sprvsnInstCdNm"), text(policy, "operInstCdNm"), text(policy, "rgtrInstCdNm"));
        return Optional.of(PolicyDraft.builder()
                .name(name)
                .organization(organization)
                .regions(regions(text(policy, "zipCd"), organization))
                .sourceCategory(join(" > ", text(policy, "lclsfNm"), text(policy, "mclsfNm")))
                .applyStartAt(period.start())
                .applyEndAt(period.end())
                .applyAlwaysOpen(period.alwaysOpen())
                .applyPeriodText(period.text())
                .applyMethodText(text(policy, "plcyAplyMthdCn"))
                .applyUrl(url(text(policy, "aplyUrlAddr")))
                .sourceUrl(first(url(text(policy, "refUrlAddr1")), url(text(policy, "refUrlAddr2"))))
                .targetText(join("\n\n", age(policy), text(policy, "addAplyQlfcCndCn"),
                        labeled("참여 제한 대상", text(policy, "ptcpPrpTrgtCn"))))
                .selectionCriteria(text(policy, "srngMthdCn"))
                .supportContent(first(text(policy, "plcySprtCn"), text(policy, "plcyExplnCn")))
                .supportPeriodText(business(text(policy, "bizPrdBgngYmd"), text(policy, "bizPrdEndYmd"),
                        text(policy, "bizPrdEtcCn")))
                .documentsText(text(policy, "sbmsnDcmntCn"))
                .sourceModifiedAt(SourceTexts.dateTime(text(policy, "lastMdfcnDt")))
                .build());
    }

    /** 대상 지역: 정책 거주지역 코드(zipCd)로 정하고, 없으면 주관기관이 지자체일 때 그 지역. 그래도 모르면 null */
    static List<PolicyRegions.Region> regions(String zipCd, String organization) {
        List<PolicyRegions.Region> regions = PolicyRegions.ofCodes(zipCd);
        if (regions != null) {
            return regions;
        }
        PolicyRegions.Region region = PolicyRegions.ofOrganization(organization);
        return region == null ? null : List.of(region);
    }

    /**
     * 신청 기간. 상시 코드면 상시. 'yyyyMMdd ~ yyyyMMdd'가 여러 번(회차) 있으면 오늘 이후에 끝나는 첫 회차를,
     * 다 지났으면 마지막 회차를 시작·마감으로 쓰고 원문을 남긴다.
     */
    static ApplyPeriod period(String code, String aplyYmd, LocalDate today) {
        if (ALWAYS_OPEN.equals(code)) {
            return ApplyPeriod.ALWAYS;
        }
        String text = aplyYmd == null ? null : text(aplyYmd.replace("\\N", "\n"));
        List<LocalDate> dates = SourceTexts.dates(text);
        if (dates.size() > 2 && dates.size() % 2 == 0) {
            LocalDate start = null;
            LocalDate end = null;
            for (int i = 0; i < dates.size(); i += 2) {
                start = dates.get(i);
                end = dates.get(i + 1);
                if (!end.isBefore(today)) {
                    break;
                }
            }
            if (!end.isBefore(start)) {
                return new ApplyPeriod(start.atStartOfDay(), SourceTexts.endOf(end), false, text);
            }
        }
        if (text == null && CLOSED.equals(code)) {
            return ApplyPeriod.textOnly("마감");
        }
        return SourceTexts.applyPeriod(text);
    }

    /** 연령 조건. 제한 없음(N)이거나 0이면 뺀다. */
    private static String age(Map<String, Object> policy) {
        if ("N".equals(text(policy, "sprtTrgtAgeLmtYn"))) {
            return null;
        }
        long min = SourceTexts.number(policy.get("sprtTrgtMinAge"));
        long max = SourceTexts.number(policy.get("sprtTrgtMaxAge"));
        if (min > 0 && max > 0) {
            return "연령: 만 " + min + "세 ~ " + max + "세";
        }
        if (min > 0) {
            return "연령: 만 " + min + "세 이상";
        }
        return max > 0 ? "연령: 만 " + max + "세 이하" : null;
    }

    /** 사업 기간 '2026.01.01 ~ 2026.12.31'(+ 기타 내용). */
    private static String business(String begin, String end, String etc) {
        LocalDate from = SourceTexts.date(begin);
        LocalDate to = SourceTexts.date(end);
        String period = from == null && to == null ? null
                : (from == null ? "" : SourceTexts.display(from)) + " ~" + (to == null ? "" : " " + SourceTexts.display(to));
        return join(" ", period == null ? null : "사업 기간 " + period.strip(), etc);
    }
}
