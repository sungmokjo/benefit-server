package com.example.benefit.domain.document.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 원문 발급 유효기간 문구 비교. 문구에서 '3개월', '30일' 같은 기간만 읽고, 읽을 수 없는 문구는 비교하지 않는다(추정 금지).
 */
public final class ValidityPeriods {

    private static final Pattern PERIOD = Pattern.compile("(\\d+)\\s*(일|주|개월|달|년)");

    private ValidityPeriods() {
    }

    public static OptionalInt toDays(String text) {
        if (text == null) {
            return OptionalInt.empty();
        }
        Matcher matcher = PERIOD.matcher(text);
        if (!matcher.find()) {
            return OptionalInt.empty();
        }
        int amount = Integer.parseInt(matcher.group(1));
        int unitDays = switch (matcher.group(2)) {
            case "일" -> 1;
            case "주" -> 7;
            case "개월", "달" -> 30;
            default -> 365;
        };
        return OptionalInt.of(amount * unitDays);
    }

    /** 정책마다 유효기간 문구가 다르면 경고 문구. 같거나 모두 없으면 empty. */
    static Optional<String> differenceWarning(Collection<String> validityTexts) {
        Set<String> distinct = new LinkedHashSet<>();
        validityTexts.forEach(text -> distinct.add(text == null || text.isBlank() ? null : text.strip()));
        if (distinct.size() < 2 || distinct.stream().allMatch(Objects::isNull)) {
            return Optional.empty();
        }
        Optional<String> shortest = distinct.stream()
                .filter(Objects::nonNull)
                .filter(text -> toDays(text).isPresent())
                .min(Comparator.comparingInt(text -> toDays(text).getAsInt()));
        return Optional.of(shortest
                .map(text -> "정책마다 발급 유효기간이 달라요. 가장 짧은 기준(" + text + ")에 맞춰 준비하세요.")
                .orElse("정책마다 발급 유효기간이 달라요. 정책별 기준을 확인하고 준비하세요."));
    }
}
