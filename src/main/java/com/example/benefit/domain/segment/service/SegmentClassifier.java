package com.example.benefit.domain.segment.service;

import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.profile.service.ProfileAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * SEG-01 규칙 기반 세그먼트 분류(AI 미사용). 해당하는 세그먼트를 모두 붙이고, 필요한 값이 없어 판단할 수 없는 세그먼트는
 * 빠진 필드와 함께 따로 돌려준다. 기준값(근속 3년, 혼인 7년, 연령 구간)은 추천 노출용이며 자격 판정에 쓰지 않는다.
 */
public final class SegmentClassifier {

    static final Set<String> STUDENT_ENROLLMENT = Set.of("ENROLLED", "ON_LEAVE");
    static final Set<String> UNIVERSITY_SCHOOL_TYPES = Set.of("JUNIOR_COLLEGE", "UNIVERSITY", "GRADUATE_SCHOOL", "CYBER_UNIVERSITY");
    static final String EMPLOYED = "EMPLOYED";
    static final String SEEKING = "SEEKING";
    static final String MARRIED = "MARRIED";
    static final int EARLY_CAREER_MAX_MONTHS = 36;
    static final int NEWLYWED_MAX_YEARS = 7;

    private SegmentClassifier() {
    }

    public static Classification classify(Map<String, Object> attributes, LocalDate today) {
        ProfileAttributes profile = new ProfileAttributes(attributes);
        Map<Segment, Check> checks = new LinkedHashMap<>();
        checks.put(Segment.UNIVERSITY_STUDENT, Check.all(
                textIn(profile, "enrollmentStatus", STUDENT_ENROLLMENT),
                textIn(profile, "schoolType", UNIVERSITY_SCHOOL_TYPES)));
        checks.put(Segment.JOB_SEEKER, textIn(profile, "employmentStatus", Set.of(SEEKING)));
        checks.put(Segment.EARLY_CAREER, Check.all(
                textIn(profile, "employmentStatus", Set.of(EMPLOYED)),
                yearMonth(profile, "employmentStartYearMonth",
                        start -> ChronoUnit.MONTHS.between(start, YearMonth.from(today)) <= EARLY_CAREER_MAX_MONTHS)));
        checks.put(Segment.WORKER, textIn(profile, "employmentStatus", Set.of(EMPLOYED)));
        checks.put(Segment.NEWLYWED, Check.all(
                textIn(profile, "maritalStatus", Set.of(MARRIED)),
                number(profile, "marriageYear",
                        year -> today.getYear() - year.intValue() <= NEWLYWED_MAX_YEARS)));
        checks.put(Segment.MIDDLE_AGED, age(profile, today, 40, 64));
        checks.put(Segment.YOUTH, age(profile, today, 19, 34));

        List<Segment> segments = new ArrayList<>();
        List<Undetermined> undetermined = new ArrayList<>();
        checks.forEach((segment, check) -> {
            switch (check.outcome()) {
                case MATCH -> segments.add(segment);
                case UNKNOWN -> undetermined.add(new Undetermined(segment, List.copyOf(check.missingFields())));
                case NO_MATCH -> {
                }
            }
        });
        if (segments.isEmpty()) {
            segments.add(Segment.DEFAULT);
        }
        return new Classification(List.copyOf(segments), List.copyOf(undetermined));
    }

    private static Check textIn(ProfileAttributes profile, String field, Set<String> accepted) {
        return profile.text(field).map(value -> Check.of(accepted.contains(value))).orElseGet(() -> Check.unknown(field));
    }

    private static Check yearMonth(ProfileAttributes profile, String field, Predicate<YearMonth> condition) {
        return profile.yearMonth(field).map(value -> Check.of(condition.test(value))).orElseGet(() -> Check.unknown(field));
    }

    private static Check number(ProfileAttributes profile, String field, Predicate<BigDecimal> condition) {
        return profile.number(field).map(value -> Check.of(condition.test(value))).orElseGet(() -> Check.unknown(field));
    }

    private static Check age(ProfileAttributes profile, LocalDate today, int min, int max) {
        Optional<Integer> age = profile.age(today);
        return age.map(value -> Check.of(value >= min && value <= max))
                .orElseGet(() -> Check.unknown(ProfileAttributes.BIRTH_YEAR_MONTH));
    }

    public record Classification(List<Segment> segments, List<Undetermined> undetermined) {
    }

    public record Undetermined(Segment segment, List<String> missingFields) {
    }

    private enum Outcome {
        MATCH, NO_MATCH, UNKNOWN
    }

    private record Check(Outcome outcome, Set<String> missingFields) {

        static Check of(boolean matched) {
            return new Check(matched ? Outcome.MATCH : Outcome.NO_MATCH, Set.of());
        }

        static Check unknown(String field) {
            return new Check(Outcome.UNKNOWN, Set.of(field));
        }

        /** 하나라도 해당하지 않으면 NO_MATCH, 그다음 판단할 수 없는 값이 있으면 UNKNOWN(빠진 필드 모두). */
        static Check all(Check... checks) {
            Set<String> missing = new LinkedHashSet<>();
            for (Check check : checks) {
                if (check.outcome() == Outcome.NO_MATCH) {
                    return check;
                }
                missing.addAll(check.missingFields());
            }
            return missing.isEmpty() ? of(true) : new Check(Outcome.UNKNOWN, missing);
        }
    }
}
