package com.example.benefit.domain.collection.service;

import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.policy.entity.Policy;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 따로 들어온 정책 가운데 같은 정책을 묶고 대표를 하나 고른다. 잘못 묶으면 받을 수 있는 정책이 목록에서 사라지므로, 확실하지 않으면 묶지 않는다.
 * <ul>
 *   <li>같은 정책: 기관이 같고, 이름에서 연도(2026년)와 끝의 흔한 말(지원·사업·안내·모집·신청·공고)을 빼면 같은 정책.
 *       '자산형성 지원(부산청년 기쁨두배통장)'처럼 끝 괄호에 다른 정책의 이름을 적은 정책도 그 정책과 같다.
 *       차수·유형·'10년 임대' 같은 숫자는 남긴다.</li>
 *   <li>온통청년은 같은 정책을 해마다, 접수 때마다 새로 올리므로 온통청년끼리도 묶는다. 다른 원천이 따로 둔 정책은 서로 다른 정책으로 본다.
 *       그래서 그런 원천의 정책이 한 묶음에 둘 이상이면 어느 쪽과 같은지 알 수 없어 온통청년끼리만 묶는다.</li>
 *   <li>대표: 마감일이 있고 신청을 받는 중 → 모집 예정 → 상시·기간 모름·1년 안에 끝남 → 오래전에 끝남 순.
 *       같으면 기간이 가장 정확한 정부24, 상시라고 적힌 정책, 나머지 원천 순. 온통청년끼리는 가장 최근 것.</li>
 * </ul>
 */
public final class PolicyDuplicates {

    /** 이름에서 흔한 말을 뺐을 때 이보다 짧게 남으면('청년 지원사업' → '청년') 빼지 않은 이름으로 비교한다. */
    private static final int MIN_NAME_LENGTH = 3;
    /** 괄호 안의 글을 다른 정책의 이름으로 볼 길이. '(의료비)'처럼 짧은 말은 종류를 나눈 것일 수 있다. */
    private static final int MIN_ALIAS_LENGTH = 5;

    private static final Pattern YEAR = Pattern.compile(
            "(?:(?<!\\d)20(?:1[5-9]|2\\d)(?!\\d)|['‘’](?:1[5-9]|2\\d)(?!\\d)|^\\s*2[3-9](?=\\s*년))\\s*(?:학년도|년도|년)?");
    private static final Pattern COMMON_ENDING = Pattern.compile("(?:지원|사업|안내|모집|신청|공고)+$");
    private static final Pattern LAST_PARENTHESES = Pattern.compile("\\(([^()]+)\\)\\s*$");
    /** 이름의 첫 낱말만으로는 어느 기관인지 알 수 없는 법인 종류와 부서 */
    private static final Pattern CORPORATION = Pattern.compile("(?:사단|재단|학교|의료|사회복지|특수)법인");
    private static final Pattern DEPARTMENT = Pattern.compile(".*(?:과|팀)");
    /** 두 시·도를 합친 곳. 기관이 시·도까지만 있으면 옛 전남·광주 가운데 어디 정책인지 알 수 없다. */
    private static final Set<String> MERGED_SIDO = Set.of("전남광주통합특별시");
    private static final int SIGUNGU_CODE_LENGTH = 5;

    private PolicyDuplicates() {
    }

    /** @return 대표가 아닌 정책 ID → 대표 정책 ID */
    public static Map<Long, Long> find(List<Row> policies, LocalDateTime now) {
        Map<String, List<Row>> groups = new LinkedHashMap<>();
        for (Row policy : policies) {
            String key = key(policy.name(), policy.organization());
            if (key != null) {
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(policy);
            }
        }
        Set<List<Row>> ambiguous = Collections.newSetFromMap(new IdentityHashMap<>());
        groups.values().stream().filter(group -> !isOnePolicy(group)).forEach(ambiguous::add);
        for (Row policy : policies) {
            joinByAlias(policy, groups, ambiguous);
        }

        Set<List<Row>> distinct = Collections.newSetFromMap(new IdentityHashMap<>());
        distinct.addAll(groups.values());
        Map<Long, Long> duplicates = new HashMap<>();
        for (List<Row> group : distinct) {
            List<Row> same = ambiguous.contains(group)
                    ? group.stream().filter(policy -> policy.source() == CollectionSource.YOUTH_CENTER).toList()
                    : group;
            if (same.size() < 2 || !isOnePolicy(same)) {
                continue;
            }
            long representative = representative(same, now).id();
            same.stream().map(Row::id).filter(id -> id != representative).forEach(id -> duplicates.put(id, representative));
        }
        return duplicates;
    }

    private static void joinByAlias(Row policy, Map<String, List<Row>> groups, Set<List<Row>> ambiguous) {
        String key = key(policy.name(), policy.organization());
        String aliasKey = aliasKey(policy.name(), policy.organization());
        List<Row> own = key == null ? null : groups.get(key);
        List<Row> named = aliasKey == null ? null : groups.get(aliasKey);
        if (own == null || named == null || own == named || ambiguous.contains(own) || ambiguous.contains(named)) {
            return;
        }
        List<Row> joined = new ArrayList<>(named);
        joined.addAll(own);
        if (isOnePolicy(joined)) {
            groups.replaceAll((k, group) -> group == own || group == named ? joined : group);
        }
    }

    /** 온통청년이 아닌 원천의 정책이 원천마다 하나 이하이고, 대상 시·군·구가 서로 다르지 않은지 */
    private static boolean isOnePolicy(List<Row> group) {
        List<CollectionSource> sources = group.stream().map(Row::source)
                .filter(source -> source != CollectionSource.YOUTH_CENTER).toList();
        return sources.size() == Set.copyOf(sources).size()
                && group.stream().map(Row::regionCode)
                .filter(code -> code != null && code.length() == SIGUNGU_CODE_LENGTH).distinct().count() <= 1;
    }

    private static Row representative(List<Row> group, LocalDateTime now) {
        Map<CollectionSource, Row> latest = new HashMap<>();
        Comparator<Row> newer = Comparator.comparing((Row policy) -> period(policy, now))
                .thenComparing(PolicyDuplicates::recency, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Row::id, Comparator.reverseOrder());
        group.forEach(policy -> latest.merge(policy.source(), policy, (a, b) -> newer.compare(a, b) <= 0 ? a : b));
        return latest.values().stream()
                .min(Comparator.comparing((Row policy) -> period(policy, now))
                        .thenComparing(policy -> policy.source() != CollectionSource.GOV24)
                        .thenComparing(policy -> !policy.applyAlwaysOpen())
                        .thenComparing(Row::source))
                .orElseThrow();
    }

    /** 순서대로 앞의 것이 대표가 된다. */
    private enum Period { OPEN_UNTIL, UPCOMING, UNSURE, LONG_ENDED }

    private static Period period(Row policy, LocalDateTime now) {
        LocalDateTime end = ApplyEnd.effective(policy.applyEndAt());
        if (policy.applyAlwaysOpen()) {
            return Period.UNSURE;
        }
        if (end == null ? Policy.saysClosed(policy.applyPeriodText()) : end.isBefore(now.minusYears(1))) {
            return Period.LONG_ENDED;
        }
        if (policy.applyStartAt() != null && policy.applyStartAt().isAfter(now)) {
            return Period.UPCOMING;
        }
        return end == null || end.isBefore(now) ? Period.UNSURE : Period.OPEN_UNTIL;
    }

    private static LocalDateTime recency(Row policy) {
        return Stream.of(policy.applyEndAt(), policy.applyStartAt(), policy.sourceModifiedAt())
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static String key(String name, String organization) {
        String organizationKey = organizationKey(organization);
        if (name == null || organizationKey == null) {
            return null;
        }
        String full = PolicyMergeKeys.normalize(name);
        String shortened = MERGED_SIDO.contains(organizationKey) ? full : shortened(name);
        String key = shortened.length() < MIN_NAME_LENGTH ? full : shortened;
        return key.isEmpty() ? null : key + "|" + organizationKey;
    }

    private static String aliasKey(String name, String organization) {
        if (name == null) {
            return null;
        }
        Matcher alias = LAST_PARENTHESES.matcher(Normalizer.normalize(name, Normalizer.Form.NFKC));
        return alias.find() && shortened(alias.group(1)).length() >= MIN_ALIAS_LENGTH
                ? key(alias.group(1), organization) : null;
    }

    private static String shortened(String name) {
        String withoutYear = YEAR.matcher(Normalizer.normalize(name, Normalizer.Form.NFKC)).replaceAll(" ");
        return COMMON_ENDING.matcher(PolicyMergeKeys.normalize(withoutYear)).replaceFirst("");
    }

    /** 어느 기관인지 알 수 없으면 null */
    private static String organizationKey(String organization) {
        if (organization == null || organization.isBlank()) {
            return null;
        }
        String[] words = organization.strip().split("\\s+");
        if (CORPORATION.matcher(words[0]).matches()) {
            return words.length == 1 ? null : PolicyMergeKeys.normalize(organization);
        }
        String key = PolicyMergeKeys.organizationKey(organization);
        return key.isEmpty() || DEPARTMENT.matcher(key).matches() ? null : key;
    }

    /** 묶는 데 쓰는 값만 담은 정책 */
    public record Row(Long id, CollectionSource source, String name, String organization, String regionCode,
                      LocalDateTime applyStartAt, LocalDateTime applyEndAt, boolean applyAlwaysOpen, String applyPeriodText,
                      LocalDateTime sourceModifiedAt) {
    }
}
