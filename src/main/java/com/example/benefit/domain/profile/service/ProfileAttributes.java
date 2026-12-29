package com.example.benefit.domain.profile.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@link com.example.benefit.domain.profile.dto.MemberProfile#attributes()} 읽기 도우미.
 * 키는 내 정보 조회(API-018)의 필드명(birthYearMonth, enrollmentStatus, employmentStatus, maritalStatus 등)이다.
 * 값이 없거나 모름(UNKNOWN)·응답 안 함(DECLINED)이면 empty — 판정에서는 판단 불가(U1)로 다룬다.
 */
public final class ProfileAttributes {

    public static final String BIRTH_YEAR_MONTH = "birthYearMonth";

    private static final Set<String> UNANSWERED = Set.of("UNKNOWN", "DECLINED");

    private final Map<String, Object> attributes;

    public ProfileAttributes(Map<String, Object> attributes) {
        this.attributes = attributes == null ? Map.of() : attributes;
    }

    public Optional<Object> value(String field) {
        Object value = attributes.get(field);
        return isUnanswered(value) ? Optional.empty() : Optional.of(value);
    }

    /** 답하지 않은 값(빈 값, 모름, 응답 안 함)인지 */
    public static boolean isUnanswered(Object value) {
        return value == null || (value instanceof String text && (text.isBlank() || UNANSWERED.contains(text)));
    }

    public Optional<String> text(String field) {
        return value(field).map(Object::toString).map(String::strip);
    }

    public Optional<BigDecimal> number(String field) {
        return value(field).flatMap(ProfileAttributes::toNumber);
    }

    public Optional<YearMonth> yearMonth(String field) {
        return text(field).flatMap(text -> {
            try {
                return Optional.of(YearMonth.parse(text));
            } catch (DateTimeParseException e) {
                return Optional.empty();
            }
        });
    }

    /** 출생연월로 계산한 만 나이(한국 시간 기준일). 태어난 달이면 생일이 지난 것으로 본다. */
    public Optional<Integer> age(LocalDate today) {
        return ageOf(BIRTH_YEAR_MONTH, today);
    }

    /** 태어난 연월을 적은 항목으로 계산한 만 나이. 세는 방법은 {@link #age}와 같다. */
    public Optional<Integer> ageOf(String birthField, LocalDate today) {
        return yearMonth(birthField).map(birth -> {
            int age = today.getYear() - birth.getYear();
            return today.getMonthValue() < birth.getMonthValue() ? age - 1 : age;
        });
    }

    /** 값이 없을 때 화면에 보여줄 응답 상태(모름 / 응답 안 함 / 입력 안 함). */
    public String unansweredLabel(String field) {
        return labelOf(attributes.get(field));
    }

    public static String labelOf(Object raw) {
        if ("UNKNOWN".equals(raw)) {
            return "모름";
        }
        if ("DECLINED".equals(raw)) {
            return "응답 안 함";
        }
        return "입력 안 함";
    }

    public static Optional<BigDecimal> toNumber(Object value) {
        if (value instanceof Number number) {
            return Optional.of(new BigDecimal(number.toString()));
        }
        if (value instanceof String text) {
            try {
                return Optional.of(new BigDecimal(text.strip()));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }
}
