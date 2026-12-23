package com.example.benefit.domain.collection.adapter;

import com.example.benefit.common.enums.PolicyType;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 원천 응답의 글·날짜·링크를 정책 열 값으로 다듬는 도구. */
final class SourceTexts {

    /** 신청 기간 해석 결과. 날짜로 다 옮기지 못한 원문은 text에 남긴다(V24 apply_period_text). */
    record ApplyPeriod(LocalDateTime start, LocalDateTime end, boolean alwaysOpen, String text) {

        static final ApplyPeriod NONE = new ApplyPeriod(null, null, false, null);
        static final ApplyPeriod ALWAYS = new ApplyPeriod(null, null, true, null);

        static ApplyPeriod textOnly(String text) {
            return new ApplyPeriod(null, null, false, text);
        }
    }

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    private static final LocalTime END_OF_DAY = LocalTime.of(23, 59, 59);
    private static final Pattern TRAILING_SPACES = Pattern.compile("[ \\t]+\\n");
    private static final Pattern MANY_NEWLINES = Pattern.compile("\\n{3,}");
    private static final Pattern DOMAIN = Pattern.compile("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(:\\d+)?([/?#].*)?$");
    /** 2026.03.01 / 2026-3-1 / 2026/03/01 / 2026년 3월 1일 / 20260301 */
    private static final Pattern DATE = Pattern.compile("(?<!\\d)(?:(\\d{4})\\s*(?:[./-]|년)\\s*(\\d{1,2})\\s*(?:[./-]|월)\\s*"
            + "(\\d{1,2})(?:\\s*일)?|(\\d{4})(\\d{2})(\\d{2}))(?!\\d)");
    private static final Pattern COMPACT_DATE_TIME = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})(\\d{2})(\\d{2})(\\d{2})$");
    private static final Pattern DATE_TIME = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})[ T](\\d{2}):(\\d{2})(?::(\\d{2}))?");
    /** 날짜 사이에서 기간을 뜻하는 표시 */
    private static final Pattern RANGE_MARK = Pattern.compile("[~∼〜]|^\\s*[-–]\\s*$|부터");
    /** 날짜·요일·시각·기간 표시를 빼고 남는 글이 없으면 날짜로 다 옮긴 것으로 본다 */
    private static final Pattern WEEKDAY = Pattern.compile("^\\s*\\([월화수목금토일]\\)");
    private static final Pattern ALWAYS_WORDS = Pattern.compile("상시|신청|접수|모집|가능|[\\s()]");
    private static final Pattern PERIOD_NOISE = Pattern.compile("\\([월화수목금토일]\\)|\\d{1,2}:\\d{2}|[~∼〜\\-–.,\\s]|부터|까지");

    private SourceTexts() {
    }

    /** 줄바꿈을 \n으로 맞추고 앞뒤·줄 끝 공백과 빈 줄 여럿을 정리한다. 내용이 없으면(빈 글, '-', 'null') null. */
    static String text(Object value) {
        if (value == null || value instanceof Map<?, ?> || value instanceof List<?>) {
            return null;
        }
        String text = value.toString().replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ');
        text = TRAILING_SPACES.matcher(text).replaceAll("\n");
        text = MANY_NEWLINES.matcher(text).replaceAll("\n\n").strip();
        return text.isEmpty() || "-".equals(text) || "null".equalsIgnoreCase(text) ? null : text;
    }

    static String text(Map<String, Object> record, String key) {
        return record == null ? null : text(record.get(key));
    }

    static String first(String... values) {
        for (String value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    /** 비지 않은 것만 같은 것은 한 번씩 이어 붙인다. 하나도 없으면 null. */
    static String join(String separator, String... parts) {
        Set<String> values = new LinkedHashSet<>();
        for (String part : parts) {
            String text = text(part);
            if (text != null) {
                values.add(text);
            }
        }
        return values.isEmpty() ? null : String.join(separator, values);
    }

    /** '[제목]\n내용'. 내용이 없으면 null. */
    static String labeled(String label, String content) {
        String text = text(content);
        return text == null ? null : "[" + label + "]\n" + text;
    }

    /** http·https 링크만. 'www.example.go.kr'처럼 주소만 있으면 https를 붙이고, 여러 개면 첫 번째. */
    static String url(Object value) {
        String text = text(value);
        if (text == null) {
            return null;
        }
        String url = text.split("\\s+")[0];
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return url;
        }
        return DOMAIN.matcher(url).matches() ? "https://" + url : null;
    }

    /** 숫자로 읽는다. 없거나 숫자가 아니면 -1. */
    static long number(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = text(value);
        if (text == null) {
            return -1;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * 원천의 지원 유형 글(정부24 지원유형, 복지로 서비스 제공 유형 등)로 정책 유형을 고른다(DAT-01: 원천의 지원유형 우선).
     * 맞는 말이 없으면 null.
     */
    static PolicyType policyType(String... labels) {
        String all = String.join(" ", Arrays.stream(labels).filter(Objects::nonNull).toList());
        if (all.isBlank()) {
            return null;
        }
        if (containsAny(all, "융자", "대출")) {
            return PolicyType.LOAN;
        }
        if (containsAny(all, "감면", "면제")) {
            return PolicyType.REDUCTION;
        }
        if (containsAny(all, "이용권", "바우처", "상품권")) {
            return PolicyType.VOUCHER;
        }
        if (containsAny(all, "장학")) {
            return PolicyType.SCHOLARSHIP;
        }
        if (containsAny(all, "현금", "보조금", "수당", "지원금")) {
            return PolicyType.CASH;
        }
        if (containsAny(all, "현물", "서비스")) {
            return PolicyType.SERVICE;
        }
        return null;
    }

    private static boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /** 글에 나온 날짜(나온 순서). 없는 날짜(2026.02.30)는 건너뛴다. */
    static List<LocalDate> dates(String text) {
        List<LocalDate> dates = new ArrayList<>();
        for (DateHit hit : hits(text)) {
            dates.add(hit.date());
        }
        return dates;
    }

    /** 글의 첫 날짜. 없으면 null. */
    static LocalDate date(String text) {
        List<DateHit> hits = hits(text);
        return hits.isEmpty() ? null : hits.getFirst().date();
    }

    /** 20261020153000 / 2026-10-20 15:30:00 / 날짜만 있으면 그날 0시. 못 읽으면 null. */
    static LocalDateTime dateTime(String raw) {
        String text = text(raw);
        if (text == null) {
            return null;
        }
        try {
            Matcher compact = COMPACT_DATE_TIME.matcher(text);
            if (compact.matches()) {
                return LocalDateTime.of(i(compact, 1), i(compact, 2), i(compact, 3), i(compact, 4), i(compact, 5), i(compact, 6));
            }
            Matcher dateTime = DATE_TIME.matcher(text);
            if (dateTime.find()) {
                return LocalDateTime.of(i(dateTime, 1), i(dateTime, 2), i(dateTime, 3), i(dateTime, 4), i(dateTime, 5),
                        dateTime.group(6) == null ? 0 : i(dateTime, 6));
            }
        } catch (DateTimeException e) {
            return null;
        }
        LocalDate date = date(text);
        return date == null ? null : date.atStartOfDay();
    }

    static String display(LocalDate date) {
        return date.format(DISPLAY_DATE);
    }

    /** 마감일의 끝(23:59:59). 9999-12-31처럼 '끝이 없음'을 뜻하는 날이면 null. */
    static LocalDateTime endOf(LocalDate date) {
        return date == null || date.getYear() >= 9999 ? null : date.atTime(END_OF_DAY);
    }

    /**
     * 신청 기간 원문을 시작·마감으로 옮긴다. '상시'면 상시 신청. 날짜 두 개가 기간 표시(~, 부터)로 이어지면 시작·마감,
     * 하나면 뒤의 '부터'·'~'는 시작, 뒤의 '까지'·앞의 '~'는 마감. 날짜·요일·시각 말고 다른 말이 있거나 다 옮기지 못하면 원문을 남긴다.
     */
    static ApplyPeriod applyPeriod(String raw) {
        String text = text(raw);
        if (text == null) {
            return ApplyPeriod.NONE;
        }
        if (text.contains("상시")) {
            // '상시 (예산 소진 시 마감)'처럼 덧붙인 말이 있으면 원문을 남긴다
            return ALWAYS_WORDS.matcher(text).replaceAll("").isEmpty() ? ApplyPeriod.ALWAYS
                    : new ApplyPeriod(null, null, true, text);
        }
        List<DateHit> hits = hits(text);
        if (hits.size() == 2) {
            DateHit from = hits.get(0);
            DateHit to = hits.get(1);
            if (RANGE_MARK.matcher(text.substring(from.end(), to.start())).find() && !to.date().isBefore(from.date())) {
                return new ApplyPeriod(from.date().atStartOfDay(), endOf(to.date()), false, onlyDates(text) ? null : text);
            }
        } else if (hits.size() == 1) {
            DateHit hit = hits.getFirst();
            String before = text.substring(0, hit.start());
            String after = WEEKDAY.matcher(text.substring(hit.end())).replaceFirst("").strip();
            if (after.startsWith("부터") || after.startsWith("~")) {
                return new ApplyPeriod(hit.date().atStartOfDay(), null, false, text);
            }
            if (after.startsWith("까지") || before.contains("~")) {
                return new ApplyPeriod(null, endOf(hit.date()), false, text);
            }
        }
        return ApplyPeriod.textOnly(text);
    }

    /** 원천이 필드를 어떤 순서로 주든 쌓는 JSON이 늘 같도록 Map 키를 정렬한다(내용 해시가 흔들리지 않게). */
    static Object sorted(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sorted = new TreeMap<>();
            map.forEach((key, item) -> sorted.put(String.valueOf(key), sorted(item)));
            return sorted;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(SourceTexts::sorted).toList();
        }
        return value;
    }

    /** 레코드에서 키를 뺀 사본(조회수처럼 매번 바뀌는 값을 해시에서 빼려고). */
    static Map<String, Object> without(Map<String, Object> record, String... keys) {
        if (record == null) {
            return null;
        }
        Map<String, Object> copy = new LinkedHashMap<>(record);
        for (String key : keys) {
            copy.remove(key);
        }
        return copy;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> map(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : null;
    }

    private static boolean onlyDates(String text) {
        return PERIOD_NOISE.matcher(DATE.matcher(text).replaceAll("")).replaceAll("").isEmpty();
    }

    private record DateHit(LocalDate date, int start, int end) {
    }

    private static List<DateHit> hits(String text) {
        List<DateHit> hits = new ArrayList<>();
        if (text == null) {
            return hits;
        }
        Matcher matcher = DATE.matcher(text);
        while (matcher.find()) {
            int base = matcher.group(1) != null ? 1 : 4;
            try {
                LocalDate date = LocalDate.of(i(matcher, base), i(matcher, base + 1), i(matcher, base + 2));
                if (date.getYear() >= 1900) {
                    hits.add(new DateHit(date, matcher.start(), matcher.end()));
                }
            } catch (DateTimeException e) {
                // 없는 날짜는 건너뛴다
            }
        }
        return hits;
    }

    private static int i(Matcher matcher, int group) {
        return Integer.parseInt(matcher.group(group));
    }
}
