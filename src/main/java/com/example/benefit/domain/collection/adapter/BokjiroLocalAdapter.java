package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceTexts.first;
import static com.example.benefit.domain.collection.adapter.SourceTexts.join;
import static com.example.benefit.domain.collection.adapter.SourceTexts.text;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.collection.service.RawPolicy;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 복지로 지자체 복지서비스(공공데이터포털 15108347). 목록에 마지막 수정일(lastModYmd)이 있어
 * 그 뒤로 못 쌓은 서비스의 상세를 먼저 다시 받는다. 개발계정 한도 1,000회/일.
 */
public class BokjiroLocalAdapter extends AbstractBokjiroAdapter {

    public static final String DEFAULT_BASE_URL = "https://apis.data.go.kr/B554287/LocalGovernmentWelfareInformations";
    public static final int DEFAULT_DAILY_LIMIT = 1000;

    public BokjiroLocalAdapter(SourceSettings settings, SourceHttp http, JsonMapper jsonMapper, Clock clock,
                               CollectedHistory history) {
        super(settings, http, jsonMapper, clock, history);
    }

    @Override
    public CollectionSource source() {
        return CollectionSource.BOKJIRO_LOCAL;
    }

    @Override
    protected String listPath() {
        return "/LcgvWelfarelist";
    }

    @Override
    protected Map<String, String> listParams() {
        return Map.of();
    }

    @Override
    protected String detailPath() {
        return "/LcgvWelfaredetailed";
    }

    @Override
    protected Map<String, String> detailParams(String serviceId) {
        return Map.of("servId", serviceId);
    }

    @Override
    protected LocalDate modifiedOn(Map<String, Object> listItem) {
        return SourceTexts.date(text(listItem, "lastModYmd"));
    }

    @Override
    public Optional<PolicyDraft> normalize(RawPolicy raw) {
        Map<String, Object> payload = payload(raw);
        Map<String, Object> list = SourceTexts.map(payload.get("list"));
        Map<String, Object> detail = SourceTexts.map(payload.get("detail"));
        String name = first(text(detail, "servNm"), text(list, "servNm"));
        if (name == null) {
            return Optional.empty();
        }
        String department = first(text(detail, "bizChrDeptNm"), text(list, "bizChrDeptNm"));
        String sido = first(text(detail, "ctpvNm"), text(list, "ctpvNm"));
        String sigungu = first(text(detail, "sggNm"), text(list, "sggNm"));
        String region = join(" ", sido, sigungu);
        LocalDate modified = SourceTexts.date(first(text(detail, "lastModYmd"), text(list, "lastModYmd")));
        return Optional.of(PolicyDraft.builder()
                .name(name)
                .organization(first(region, department))
                .regions(PolicyRegions.ofNames(sido, sigungu))
                .policyType(SourceTexts.policyType(first(text(detail, "srvPvsnNm"), text(list, "srvPvsnNm"))))
                .sourceCategory(first(text(list, "intrsThemaNmArray"), text(detail, "intrsThemaNmArray")))
                .applyMethodText(first(text(detail, "aplyMtdCn"), text(detail, "aplyMtdNm"), text(list, "aplyMtdNm")))
                .sourceUrl(SourceTexts.url(text(list, "servDtlLink")))
                .targetText(text(detail, "sprtTrgtCn"))
                .selectionCriteria(text(detail, "slctCritCn"))
                .supportContent(first(text(detail, "alwServCn"), text(detail, "servDgst"), text(list, "servDgst")))
                .supportPeriodText(join(" / ", enforcement(text(detail, "enfcBgngYmd"), text(detail, "enfcEndYmd")),
                        cycle(first(text(detail, "sprtCycNm"), text(list, "sprtCycNm")))))
                .contactText(first(entries(detail == null ? null : detail.get("inqplCtadrList"), "wlfareInfoReldNm",
                        "wlfareInfoReldCn"), department))
                .lawBasis(entries(detail == null ? null : detail.get("baslawList"), "wlfareInfoReldNm", null))
                .documentsText(entries(detail == null ? null : detail.get("basfrmList"), "wlfareInfoReldNm", null))
                .sourceModifiedAt(modified == null ? null : modified.atStartOfDay())
                .build());
    }

    /** 시행 기간 '2016.01.01 ~ 2026.12.31'. 끝이 99991231이면 '2016.01.01 ~'. */
    private static String enforcement(String begin, String end) {
        LocalDate from = SourceTexts.date(begin);
        if (from == null) {
            return null;
        }
        LocalDate to = SourceTexts.date(end);
        return "시행 " + SourceTexts.display(from) + " ~" + (to == null || to.getYear() >= 9999 ? "" : " " + SourceTexts.display(to));
    }

    private static String cycle(String cycle) {
        return cycle == null ? null : "지원 주기: " + cycle;
    }
}
