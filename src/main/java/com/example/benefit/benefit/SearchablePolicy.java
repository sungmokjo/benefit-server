package com.example.benefit.benefit;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.policy.repository.PolicyRepository.SearchRow;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 검색에서 정책을 고르고 줄 세우는 데 쓰는 값만 담은 정책(메모리에 둔다). 카드에 보여 줄 내용은 여기서 쓰지 않고 DB에서 읽는다.
 *
 * @param regions   대상 지역 코드(2·5자리). 비어 있으면 전국
 * @param text      이름·기관·지원 내용·지원 대상을 {@link #normalize}해 줄바꿈으로 이은 글. 찾는 말에는 줄바꿈이 없어 두 칸에 걸쳐 찾지 않는다
 * @param names     이름과, 이 정책이 대표라 목록에서 뺀 같은 정책들의 이름. 이름으로 찾을 때 쓰게 글자만 남겼다({@link PolicyNameKeyword#letters})
 * @param organization 글자만 남긴 기관 이름. 없으면 빈 글자
 * @param mentioned 이름이나 지원 대상이 직접 말하는 대상
 */
record SearchablePolicy(Long id, PolicyType policyType, Category category, List<String> regions,
                        LocalDateTime applyEndAt, boolean applyAlwaysOpen, LocalDateTime createdAt,
                        String text, List<String> names, String organization, Set<Segment> mentioned) {

    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** @param hiddenNames 이 정책이 대표라 목록에서 뺀 같은 정책들의 이름. 그 이름으로도 이 정책을 찾는다 */
    static SearchablePolicy of(SearchRow row, List<String> hiddenNames) {
        // 대상 지역 전체(regionCodes)가 있으면 그것을, 없으면 대표 지역(regionCode)을 본다
        String regions = row.regionCodes() != null ? row.regionCodes() : row.regionCode();
        return new SearchablePolicy(row.id(), row.policyType(), row.category(),
                regions == null ? List.of() : List.of(regions.split(",")),
                row.applyEndAt(), row.applyAlwaysOpen(), row.createdAt(),
                Stream.concat(Stream.of(row.name(), row.organization(), row.supportContent(), row.targetText()), hiddenNames.stream())
                        .map(text -> text == null ? "" : normalize(text))
                        .collect(Collectors.joining("\n")),
                Stream.concat(Stream.of(row.name()), hiddenNames.stream()).filter(Objects::nonNull)
                        .map(PolicyNameKeyword::letters).distinct().toList(),
                row.organization() == null ? "" : PolicyNameKeyword.letters(row.organization()),
                SegmentWords.mentionedIn(row.name(), row.targetText()));
    }

    /** 띄어쓰기·줄바꿈을 빼고 대소문자와 전각·반각을 같게 한다. "청년 월세"로 "청년월세"·"청년\n월세"를 찾는다. */
    static String normalize(String text) {
        return SPACES.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /**
     * 그 지역에서 신청할 수 있는 정책인지. 전국 정책은 언제나 그렇다.
     *
     * @param city   시군구 코드. 구면 그 구가 있는 시
     * @param prefix 그 지역과 그 안의 지역 코드가 모두 이것으로 시작한다
     * @param sido   시·도 코드(시·도 전역 정책)
     */
    boolean covers(String city, String prefix, String sido) {
        return regions.isEmpty() || regions.stream()
                .anyMatch(region -> region.startsWith(prefix) || region.equals(city) || region.equals(sido));
    }
}
