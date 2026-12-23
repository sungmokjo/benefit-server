package com.example.benefit.domain.document.service;

import java.time.LocalDate;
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

    /** '2026년 1월 1일 이후 발급분'의 날짜는 기간이 아니다. */
    private static final Pattern PERIOD = Pattern.compile("(?<!\\d)(?<!월\\s?)(\\d{1,3})\\s*(일|주|개월|달|년)");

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

    /** 문구에 적힌 기간. 예: "발급일로부터 3개월 이내" → "3개월" */
    public static Optional<String> periodOf(String text) {
        return find(text).map(matcher -> matcher.group(1) + matcher.group(2));
    }

    /** 그날 발급한 서류를 쓸 수 있는 마지막 날(달력 기준). 문구에서 기간을 읽을 수 없으면 empty. */
    public static Optional<LocalDate> validUntil(String text, LocalDate issuedOn) {
        return find(text).map(matcher -> {
            int amount = Integer.parseInt(matcher.group(1));
            return switch (matcher.group(2)) {
                case "일" -> issuedOn.plusDays(amount);
                case "주" -> issuedOn.plusWeeks(amount);
                case "개월", "달" -> issuedOn.plusMonths(amount);
                default -> issuedOn.plusYears(amount);
            };
        });
    }

    private static Optional<Matcher> find(String text) {
        return Optional.ofNullable(text).map(PERIOD::matcher).filter(Matcher::find);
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
