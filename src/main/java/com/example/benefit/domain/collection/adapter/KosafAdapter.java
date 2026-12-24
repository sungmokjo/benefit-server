package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceTexts.join;
import static com.example.benefit.domain.collection.adapter.SourceTexts.labeled;
import static com.example.benefit.domain.collection.adapter.SourceTexts.text;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.adapter.SourceTexts.ApplyPeriod;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.policy.service.SourceHash;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 한국장학재단 학자금지원정보(대학생)(공공데이터포털 15028252). 달마다 올라오는 파일 데이터를 포털이 API로 바꿔 주는데,
 * 파일마다 주소(uddi)가 달라 OpenAPI 문서(인증키 없이 열림)에서 이름 끝 날짜가 가장 늦은 파일을 골라 통째로 받는다.
 * 행에 고정 ID가 없어(번호는 행 순서) 운영기관명·상품명·상품구분·학자금유형구분의 해시를 원천 정책 ID로 쓰고,
 * 한 파일에 같은 값이 또 나오면 #2, #3을 붙인다. 국가장학금은 이 자료에 없어 운영자가 직접 등록한다(DAT-01).
 */
@Slf4j
public class KosafAdapter extends AbstractOdcloudAdapter {

    public static final String DEFAULT_DOCS_URL = "https://infuser.odcloud.kr/oas/docs?namespace=15028252/v1";
    /** 모집 시작일과 종료일을 한 글로 이을 때 사이에 넣는 말 */
    static final String PERIOD_SEPARATOR = " ~ ";
    public static final int DEFAULT_DAILY_LIMIT = 10_000;

    private static final Pattern FILE_DATE = Pattern.compile("(?<!\\d)(\\d{8})(?!\\d)");

    record DataFile(String path, LocalDate date) {
    }

    private final URI docsUrl;
    /** 이번 수집에서 받은 파일의 기준일. normalize가 원천 수정 시각으로 쓴다(내용이 바뀐 정책에만 기록된다). */
    private volatile LocalDate fileDate;

    public KosafAdapter(SourceSettings settings, URI docsUrl, SourceHttp http, JsonMapper jsonMapper, Clock clock) {
        super(settings, http, jsonMapper, clock);
        this.docsUrl = docsUrl;
    }

    @Override
    public CollectionSource source() {
        return CollectionSource.KOSAF;
    }

    @Override
    public void healthCheck() {
        checkPage(latestFile().path());
    }

    @Override
    public void fetch(RunMode mode, LocalDate since, Consumer<RawPolicy> sink) {
        DataFile file = latestFile();
        fileDate = file.date();
        Map<String, Integer> seen = new HashMap<>();
        int rows = pages(file.path(), Map.of(), settings.pageSize(), row -> {
            String key = Stream.of("운영기관명", "상품명", "상품구분", "학자금유형구분")
                    .map(field -> {
                        String value = text(row, field);
                        return value == null ? "" : value;
                    })
                    .collect(Collectors.joining("|"));
            String id = SourceHash.of(key);
            int occurrence = seen.merge(id, 1, Integer::sum);
            sink.accept(raw(occurrence == 1 ? id : id + "#" + occurrence, SourceTexts.without(row, "번호")));
        });
        log.info("KOSAF: file={} ({}), rows={}", file.path(), file.date(), rows);
    }

    /** OpenAPI 문서에서 이름(summary) 끝 날짜가 가장 늦은 파일. 문서 조회는 포털 호출 한도에 세지 않는다. */
    DataFile latestFile() {
        Map<String, Object> paths = SourceTexts.map(readJson(http.get(docsUrl, Map.of(), settings.key())).get("paths"));
        DataFile latest = null;
        if (paths != null) {
            for (Map.Entry<String, Object> path : paths.entrySet()) {
                Map<String, Object> operation = SourceTexts.map(path.getValue());
                LocalDate date = fileDate(text(operation == null ? null : SourceTexts.map(operation.get("get")), "summary"));
                if (date != null && (latest == null || date.isAfter(latest.date()))) {
                    latest = new DataFile(path.getKey(), date);
                }
            }
        }
        if (latest == null) {
            throw new SourceFormatException("한국장학재단 OpenAPI 문서에서 자료 파일을 찾지 못했어요(응답 형식 변경 의심)");
        }
        return latest;
    }

    private static LocalDate fileDate(String summary) {
        if (summary == null) {
            return null;
        }
        Matcher matcher = FILE_DATE.matcher(summary);
        String last = null;
        while (matcher.find()) {
            last = matcher.group(1);
        }
        return last == null ? null : SourceTexts.date(last);
    }

    @Override
    public Optional<PolicyDraft> normalize(RawPolicy raw) {
        Map<String, Object> row = payload(raw);
        String name = text(row, "상품명");
        if (name == null) {
            return Optional.empty();
        }
        String kind = join(" > ", text(row, "상품구분"), text(row, "학자금유형구분"));
        ApplyPeriod period = period(text(row, "모집시작일"), text(row, "모집종료일"));
        String homepage = SourceTexts.url(text(row, "홈페이지 주소"));
        LocalDate modified = fileDate;
        return Optional.of(PolicyDraft.builder()
                .name(name)
                .organization(text(row, "운영기관명"))
                .region(PolicyRegions.ofOrganization(text(row, "운영기관명")))
                .policyType(kind != null && kind.contains("대출") ? PolicyType.LOAN : PolicyType.SCHOLARSHIP)
                .category(Category.SCHOLARSHIP_EDU)
                .sourceCategory(kind)
                .applyStartAt(period.start())
                .applyEndAt(period.end())
                .applyPeriodText(period.text())
                .applyUrl(homepage)
                .sourceUrl(homepage)
                .targetText(join("\n\n",
                        join("\n", line("대학", text(row, "대학구분")), line("학년", text(row, "학년구분")),
                                line("학과", text(row, "학과구분"))),
                        labeled("성적 기준", text(row, "성적기준 상세내용")),
                        labeled("소득 기준", text(row, "소득기준 상세내용")),
                        labeled("특정 자격", text(row, "특정자격 상세내용")),
                        labeled("지역 거주", text(row, "지역거주여부 상세내용")),
                        labeled("자격 제한", text(row, "자격제한 상세내용")),
                        labeled("추천 필요 여부", text(row, "추천필요여부 상세내용"))))
                .selectionCriteria(join("\n\n", text(row, "선발방법 상세내용"),
                        labeled("선발 인원", text(row, "선발인원 상세내용"))))
                .supportContent(text(row, "지원내역 상세내용"))
                .documentsText(text(row, "제출서류 상세내용"))
                .sourceModifiedAt(modified == null ? null : modified.atStartOfDay())
                .build());
    }

    /** 모집 시작일과 종료일을 모두 읽을 수 있으면 날짜로, 아니면 두 글을 이어 원문으로 둔다. */
    static ApplyPeriod period(String startText, String endText) {
        LocalDate start = SourceTexts.date(startText);
        LocalDate end = SourceTexts.date(endText);
        return start != null && end != null && !end.isBefore(start)
                ? new ApplyPeriod(start.atStartOfDay(), SourceTexts.endOf(end), false, null)
                : ApplyPeriod.textOnly(join(PERIOD_SEPARATOR, startText, endText));
    }

    private static String line(String label, String value) {
        return value == null ? null : label + ": " + value;
    }
}
