package com.example.benefit.global.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 문장에서 숫자 표현을 뽑아 값으로 정규화한다. '50만원'과 '500,000원'은 같은 값(500000)이 된다.
 * 소수점은 % 앞에서만 읽는다('12.22'는 날짜로 보고 12와 22로 나눈다).
 */
final class NumberTokens {

    private static final Pattern NUMBER = Pattern.compile(
            "(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d+(?=\\s*%))?\\s*(억|천만|백만|만|천)?");

    private NumberTokens() {
    }

    /** 출력 쪽: '1억 2천만'처럼 이어진 단위는 합친 값 하나로 본다. */
    static Set<BigDecimal> of(String text) {
        Set<BigDecimal> values = new LinkedHashSet<>();
        for (List<Part> group : groups(text)) {
            values.add(sum(group));
        }
        return values;
    }

    /** 원문 쪽: 합친 값과 각 부분 값을 모두 허용 값으로 둔다. */
    static Set<BigDecimal> allowedFrom(String text) {
        Set<BigDecimal> values = new LinkedHashSet<>();
        for (List<Part> group : groups(text)) {
            values.add(sum(group));
            group.forEach(part -> {
                values.add(part.value());
                values.add(part.number());
            });
        }
        return values;
    }

    private static List<List<Part>> groups(String text) {
        List<List<Part>> groups = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return groups;
        }
        Matcher matcher = NUMBER.matcher(text);
        List<Part> current = new ArrayList<>();
        int lastEnd = -1;
        while (matcher.find()) {
            BigDecimal number = new BigDecimal(matcher.group(1).replace(",", "")
                    + (matcher.group(2) == null ? "" : matcher.group(2)));
            BigDecimal multiplier = multiplier(matcher.group(3));
            Part part = new Part(normalize(number), normalize(number.multiply(multiplier)), multiplier);
            boolean continues = !current.isEmpty()
                    && text.substring(lastEnd, matcher.start()).isBlank()
                    && current.getLast().multiplier().compareTo(multiplier) > 0
                    && multiplier.compareTo(BigDecimal.ONE) > 0
                    && current.getLast().multiplier().compareTo(BigDecimal.ONE) > 0;
            if (!continues && !current.isEmpty()) {
                groups.add(current);
                current = new ArrayList<>();
            }
            current.add(part);
            lastEnd = matcher.end();
        }
        if (!current.isEmpty()) {
            groups.add(current);
        }
        return groups;
    }

    private static BigDecimal sum(List<Part> group) {
        return normalize(group.stream().map(Part::value).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal multiplier(String unit) {
        if (unit == null) {
            return BigDecimal.ONE;
        }
        return switch (unit) {
            case "억" -> BigDecimal.valueOf(100_000_000L);
            case "천만" -> BigDecimal.valueOf(10_000_000L);
            case "백만" -> BigDecimal.valueOf(1_000_000L);
            case "만" -> BigDecimal.valueOf(10_000L);
            default -> BigDecimal.valueOf(1_000L);
        };
    }

    static BigDecimal normalize(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }

    private record Part(BigDecimal number, BigDecimal value, BigDecimal multiplier) {
    }
}
