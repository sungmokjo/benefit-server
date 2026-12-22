package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceTexts.first;
import static com.example.benefit.domain.collection.adapter.SourceTexts.text;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.collection.service.RawPolicy;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 복지로 중앙부처 복지서비스(공공데이터포털 15090532). 목록(callTp=L)·상세(callTp=D). 수정일을 주지 않아
 * 이미 쌓은 서비스는 남는 호출로 돌아가며 다시 확인한다. 개발계정 한도 100회/일.
 */
public class BokjiroCentralAdapter extends AbstractBokjiroAdapter {

    public static final String DEFAULT_BASE_URL = "https://apis.data.go.kr/B554287/NationalWelfareInformationsV001";
    public static final int DEFAULT_DAILY_LIMIT = 100;

    public BokjiroCentralAdapter(SourceSettings settings, SourceHttp http, JsonMapper jsonMapper, Clock clock,
                                 CollectedHistory history) {
        super(settings, http, jsonMapper, clock, history);
    }

    @Override
    public CollectionSource source() {
        return CollectionSource.BOKJIRO_CENTRAL;
    }

    @Override
    protected String listPath() {
        return "/NationalWelfarelistV001";
    }

    /** srchKeyCode 003 = 서비스명+서비스내용(검색어 없이 전체) */
    @Override
    protected Map<String, String> listParams() {
        return Map.of("callTp", "L", "srchKeyCode", "003");
    }

    @Override
    protected String detailPath() {
        return "/NationalWelfaredetailedV001";
    }

    @Override
    protected Map<String, String> detailParams(String serviceId) {
        return Map.of("callTp", "D", "servId", serviceId);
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
        String cycle = first(text(detail, "sprtCycNm"), text(list, "sprtCycNm"));
        String detailLink = SourceTexts.url(text(list, "servDtlLink"));
        return Optional.of(PolicyDraft.builder()
                .name(name)
                .organization(first(text(detail, "jurMnofNm"), text(list, "jurMnofNm")))
                .regions(PolicyRegions.NATIONWIDE)
                .policyType(SourceTexts.policyType(first(text(detail, "srvPvsnNm"), text(list, "srvPvsnNm"))))
                .sourceCategory(first(text(list, "intrsThemaArray"), text(detail, "intrsThemaArray")))
                .applyMethodText(entries(detail == null ? null : detail.get("applmetList"), "servSeDetailNm",
                        "servSeDetailLink"))
                .applyUrl("Y".equals(text(list, "onapPsbltYn")) ? detailLink : null)
                .sourceUrl(detailLink)
                .targetText(text(detail, "tgtrDtlCn"))
                .selectionCriteria(text(detail, "slctCritCn"))
                .supportContent(first(text(detail, "alwServCn"), text(detail, "wlfareInfoOutlCn"), text(list, "servDgst")))
                .supportPeriodText(cycle == null ? null : "지원 주기: " + cycle)
                .contactText(SourceTexts.join("\n", first(text(detail, "rprsCtadr"), text(list, "rprsCtadr")),
                        entries(detail == null ? null : detail.get("inqplCtadrList"), "servSeDetailNm", "servSeDetailLink")))
                .lawBasis(entries(detail == null ? null : detail.get("baslawList"), "servSeDetailNm", null))
                .documentsText(entries(detail == null ? null : detail.get("basfrmList"), "servSeDetailNm", null))
                .build());
    }
}
