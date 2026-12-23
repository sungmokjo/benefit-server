package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.policy.entity.AmountCycle;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 지원 내용 원문에서 지원 금액을 찾는다(DAT-01 정규화). 틀리기 쉬운 일이라 확실한 것만 숫자로 남긴다.
 * <ul>
 *   <li>금액 글(amountText): 첫 지원 금액이 든 줄을 원문 그대로. 머리 기호와 '지원금액:' 같은 짧은 머리말은 떼고,
 *       길면 그 문장, 그래도 길면 금액 앞뒤만 남긴다.</li>
 *   <li>금액·주기·정액 여부(amountValue·Cycle·Exact): 지원 금액이 한 가지뿐일 때만. 가구원 수별·구간별처럼 여러 가지거나
 *       '10~30만 원' 같은 범위면 글만 남긴다. 주기는 금액 앞뒤의 '월·매월', '연·매년', '1회·일시' 같은 말로 정하고,
 *       '최대·이내·까지·한도·상당' 같은 말이 붙으면 정액이 아니다.</li>
 *   <li>'월 소득 200만 원 이하'처럼 소득·재산 기준이거나 '미만·초과·이하'가 붙은 금액은 지원 금액이 아닌 기준으로 보고 뺀다.</li>
 * </ul>
 */
final class PolicyAmounts {
    record Amount(String text, Long value, AmountCycle cycle, boolean exact) {
    }

    /** '20만 원', '1,000,000원', '1억 5천만원', '3.3만원', '5천 원' */
    private static final Pattern MONEY = Pattern.compile(
            "(?<![\\d.,])((?:\\d[\\d,]*(?:\\.\\d+)?\\s*(?:억|천만|백만|만|천)\\s*)+(?:\\d[\\d,]*\\s*)?|\\d[\\d,]*\\s*)원");
    private static final Pattern PART = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(억|천만|백만|만|천)?");
    private static final BigDecimal MAX_WON = new BigDecimal("10000000000000");

    private static final int BEFORE = 12;
    private static final int AFTER = 10;
    private static final int TEXT_LENGTH = 100;
    private static final int TEXT_CONTEXT = 40;

    private static final Pattern CRITERION_BEFORE = Pattern.compile("소득|재산|매출|연봉|부채|보험료");
    private static final Pattern CRITERION_AFTER = Pattern.compile("^\\s*(?:미만|초과|이하(?!\\s*(?:로|으로)?\\s*(?:지원|지급|보조|감면|할인|대출|보장)))");
    private static final Pattern RANGE_BEFORE = Pattern.compile("[~∼〜]\\s*$|\\d\\s*(?:억|천만|백만|만|천)?\\s*-\\s*$");
    private static final Pattern RANGE_AFTER = Pattern.compile("^\\s*[~∼〜-]\\s*\\d");
    private static final Pattern NOT_EXACT_BEFORE = Pattern.compile("최대|최고|최소|최저|평균|한도|상한|(?<![가-힣])약\\s*$");
    private static final Pattern NOT_EXACT_AFTER = Pattern.compile("^\\s*(?:이내|까지|한도|상당|내외|정도|이상|이하|차등|범위|내에서|가량)");
    private static final Pattern MONTHLY_BEFORE = Pattern.compile("매월|매달|월간|(?<![\\d가-힣])월(?=\\s|최대|최고|평균|\\d|$)");
    private static final Pattern MONTHLY_AFTER = Pattern.compile("^\\s*(?:/\\s*월|\\(월\\)|씩\\s*매월)");
    private static final Pattern YEARLY_BEFORE = Pattern.compile("매년|연간|년간|1년|(?<![\\d가-힣])[연년](?=\\s|최대|최고|평균|\\d|$)");
    private static final Pattern YEARLY_AFTER = Pattern.compile("^\\s*(?:/\\s*[연년]|\\([연년]\\))");
    private static final Pattern ONCE_BEFORE = Pattern.compile("1회|일시|최초|생애");
    private static final Pattern ONCE_AFTER = Pattern.compile("^\\s*(?:\\(?1회|일시)");

    private static final Pattern BULLET = Pattern.compile("^\\s*(?:[○◦•●▪■□◎※►▶\\-–·*]+|\\(?\\d{1,2}[.)]|[가나다라마바사아자차카타파하][.)]|[①-⑳])\\s*");
    private static final Pattern LABEL = Pattern.compile("^[^:：\\d]{1,12}[:：]\\s*");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?])\\s+");

    private record Hit(String line, int start, int end, long value, AmountCycle cycle, boolean qualified, boolean ranged) {
    }

    private PolicyAmounts() {
    }

    /** 지원 금액이 없으면 null. */
    static Amount find(String supportContent) {
        if (supportContent == null || supportContent.isBlank()) {
            return null;
        }
        List<Hit> hits = new ArrayList<>();
        for (String line : supportContent.split("\\R")) {
            Matcher matcher = MONEY.matcher(line);
            while (matcher.find()) {
                Long value = won(matcher.group(1));
                if (value == null) {
                    continue;
                }
                String before = line.substring(Math.max(0, matcher.start() - BEFORE), matcher.start());
                String after = line.substring(matcher.end(), Math.min(line.length(), matcher.end() + AFTER));
                if (CRITERION_BEFORE.matcher(before).find() || CRITERION_AFTER.matcher(after).find()) {
                    continue;
                }
                hits.add(new Hit(line, matcher.start(), matcher.end(), value, cycle(before, after),
                        NOT_EXACT_BEFORE.matcher(before).find() || NOT_EXACT_AFTER.matcher(after).find(),
                        RANGE_BEFORE.matcher(before).find() || RANGE_AFTER.matcher(after).find()));
            }
        }
        if (hits.isEmpty()) {
            return null;
        }
        Hit first = hits.getFirst();
        String text = excerpt(first);
        boolean single = hits.stream().map(Hit::value).distinct().count() == 1 && hits.stream().noneMatch(Hit::ranged);
        if (!single) {
            return new Amount(text, null, null, false);
        }
        return new Amount(text, first.value(), first.cycle(), !first.qualified());
    }

    /** '1억 5천만' → 150,000,000. 원 단위로 떨어지지 않거나 너무 크면 null. */
    static Long won(String digits) {
        BigDecimal total = BigDecimal.ZERO;
        Matcher part = PART.matcher(digits);
        while (part.find()) {
            BigDecimal number;
            try {
                number = new BigDecimal(part.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return null;
            }
            total = total.add(number.multiply(unit(part.group(2))));
        }
        if (total.signum() <= 0 || total.compareTo(MAX_WON) > 0 || total.stripTrailingZeros().scale() > 0) {
            return null;
        }
        return total.longValueExact();
    }

    private static BigDecimal unit(String unit) {
        if (unit == null) {
            return BigDecimal.ONE;
        }
        return switch (unit) {
            case "억" -> new BigDecimal("100000000");
            case "천만" -> new BigDecimal("10000000");
            case "백만" -> new BigDecimal("1000000");
            case "만" -> new BigDecimal("10000");
            case "천" -> new BigDecimal("1000");
            default -> BigDecimal.ONE;
        };
    }

    /** 앞뒤 말로 정한 주기. '연 1회'는 연, '월 1회'는 월. 모르면 null. */
    private static AmountCycle cycle(String before, String after) {
        if (MONTHLY_BEFORE.matcher(before).find() || MONTHLY_AFTER.matcher(after).find()) {
            return AmountCycle.MONTHLY;
        }
        if (YEARLY_BEFORE.matcher(before).find() || YEARLY_AFTER.matcher(after).find()) {
            return AmountCycle.YEARLY;
        }
        if (ONCE_BEFORE.matcher(before).find() || ONCE_AFTER.matcher(after).find()) {
            return AmountCycle.ONCE;
        }
        return null;
    }

    /** 금액이 든 줄(머리 기호·짧은 머리말을 뗀 것). 길면 그 문장, 그래도 길면 금액 앞뒤. */
    private static String excerpt(Hit hit) {
        String line = hit.line();
        int start = hit.start();
        int end = hit.end();
        for (Pattern prefix : List.of(BULLET, LABEL)) {
            Matcher matcher = prefix.matcher(line);
            if (matcher.find() && matcher.end() <= start) {
                line = line.substring(matcher.end());
                start -= matcher.end();
                end -= matcher.end();
            }
        }
        if (line.strip().length() <= TEXT_LENGTH) {
            return line.strip();
        }
        int sentenceStart = 0;
        Matcher boundary = SENTENCE_END.matcher(line);
        while (boundary.find()) {
            if (boundary.end() <= start) {
                sentenceStart = boundary.end();
            } else if (boundary.start() >= end) {
                String sentence = line.substring(sentenceStart, boundary.start()).strip();
                if (sentence.length() <= TEXT_LENGTH) {
                    return sentence;
                }
                break;
            }
        }
        if (sentenceStart > 0 && line.length() - sentenceStart <= TEXT_LENGTH) {
            return line.substring(sentenceStart).strip();
        }
        int from = Math.max(0, start - TEXT_CONTEXT);
        int to = Math.min(line.length(), end + TEXT_CONTEXT);
        return (from > 0 ? "…" : "") + line.substring(from, to).strip() + (to < line.length() ? "…" : "");
    }
}
