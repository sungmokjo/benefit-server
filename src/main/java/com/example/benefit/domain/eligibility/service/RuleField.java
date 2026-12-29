package com.example.benefit.domain.eligibility.service;

import static com.example.benefit.domain.eligibility.entity.RuleOperator.BETWEEN;
import static com.example.benefit.domain.eligibility.entity.RuleOperator.EQ;
import static com.example.benefit.domain.eligibility.entity.RuleOperator.GTE;
import static com.example.benefit.domain.eligibility.entity.RuleOperator.IN;
import static com.example.benefit.domain.eligibility.entity.RuleOperator.LTE;

import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 규칙 파일에 쓸 수 있는 회원 정보와, 정보마다 쓸 수 있는 연산자·값. 상황 입력에 있는 정보만 둔다. */
enum RuleField {

    AGE(ConditionEvaluator.AGE, "나이", Kind.NUMBER, 0, 120),
    GENDER("gender", "성별", "MALE", "FEMALE"),
    SIGUNGU_CODE(ConditionEvaluator.SIGUNGU_CODE, "거주 지역", Kind.REGION, 0, 0),
    HOUSEHOLD_SIZE(ConditionEvaluator.HOUSEHOLD_SIZE, "가구원 수", Kind.NUMBER, 1, 20),
    HOUSEHOLD_TYPE(ConditionEvaluator.HOUSEHOLD_TYPE, "가구 형태",
            "ONE_PERSON", "SINGLE_PARENT", "MULTI_CHILD", "GRANDPARENT", "GENERAL"),
    SEPARATE_HOUSEHOLD("separateHousehold", "세대 분리 여부", Kind.YES_NO, 0, 0),
    MONTHLY_INCOME(ConditionEvaluator.MONTHLY_INCOME, "가구 소득", Kind.MEDIAN_PERCENT, 1, 1000),
    RECOGNIZED_INCOME(ConditionEvaluator.RECOGNIZED_INCOME, "소득인정액", Kind.MEDIAN_PERCENT, 1, 1000),
    WELFARE_STATUS(ConditionEvaluator.WELFARE_STATUS, "수급 자격",
            "LIVELIHOOD_OR_MEDICAL", "HOUSING_OR_EDUCATION", "NEAR_POOR", "NONE"),
    KOSAF_BRACKET(ConditionEvaluator.KOSAF_BRACKET, "학자금 지원구간", Kind.ORDERED_CODE, "GA", "NA", "DA", "RA", "MA"),
    ENROLLMENT_STATUS(ConditionEvaluator.ENROLLMENT_STATUS, "재학 상태",
            "ENROLLED", "ON_LEAVE", "GRADUATING", "GRADUATED", "NOT_ENROLLED"),
    SCHOOL_TYPE(ConditionEvaluator.SCHOOL_TYPE, "학교 종류",
            "HIGH_SCHOOL", "JUNIOR_COLLEGE", "UNIVERSITY", "GRADUATE_SCHOOL", "CYBER_UNIVERSITY"),
    GRADE(ConditionEvaluator.GRADE, "학년", Kind.NUMBER, 1, 6),
    EMPLOYMENT_STATUS(ConditionEvaluator.EMPLOYMENT_STATUS, "취업 상태", "EMPLOYED", "SEEKING", "NOT_SEEKING", "SELF_EMPLOYED"),
    WORK_FIELD(ConditionEvaluator.WORK_FIELD, "하는 일", "FARMING", "BUSINESS", "ART", "NONE"),
    MARITAL_STATUS("maritalStatus", "혼인 상태", "SINGLE", "MARRIED"),
    CHILD_COUNT(ConditionEvaluator.CHILD_COUNT, "자녀 수", Kind.NUMBER, 0, 20),
    YOUNGEST_CHILD_AGE(ConditionEvaluator.YOUNGEST_CHILD_AGE, "자녀 나이", Kind.CHILD_AGE, 0, 40),
    PREGNANCY_STATUS(ConditionEvaluator.PREGNANCY_STATUS, "임신·출산", "PREGNANT", "AFTER_BIRTH", "AFTER_LOSS", "PREPARING", "NONE"),
    HOUSING_TYPE("housingType", "주거 형태", "MONTHLY_RENT", "JEONSE", "OWNED", "WITH_PARENTS", "DORMITORY", "RENT_FREE"),
    HOMELESS("homeless", "무주택 여부", Kind.YES_NO, 0, 0),
    DISABILITY("disability", "장애 여부", Kind.YES_NO, 0, 0),
    VETERAN("veteran", "국가보훈 대상 여부", Kind.YES_NO, 0, 0),
    MULTICULTURAL("multicultural", "다문화가정 여부", Kind.YES_NO, 0, 0),
    NORTH_KOREAN_DEFECTOR("northKoreanDefector", "북한이탈주민 여부", Kind.YES_NO, 0, 0);

    enum Kind {
        /** 정수 */
        NUMBER(EQ, IN, BETWEEN, GTE, LTE),
        /** 자녀 나이. 회원이 막내의 나이만 알려 주므로 '이상' 기준은 비교할 수 없다 */
        CHILD_AGE(BETWEEN, LTE),
        /** 순서가 있는 코드(낮은 구간부터) */
        ORDERED_CODE(EQ, IN, BETWEEN, GTE, LTE),
        CODE(EQ, IN),
        /** 시·도 두 자리 또는 시·군·구 다섯 자리 */
        REGION(EQ, IN),
        YES_NO(EQ),
        /** 기준중위소득 대비 %. '이하' 기준만 비교할 수 있다 */
        MEDIAN_PERCENT(LTE);

        final Set<RuleOperator> operators;

        Kind(RuleOperator... operators) {
            this.operators = Set.of(operators);
        }
    }

    final String key;
    final String label;
    final Kind kind;
    private final int min;
    private final int max;
    private final List<String> codes;

    RuleField(String key, String label, Kind kind, int min, int max) {
        this(key, label, kind, min, max, List.of());
    }

    RuleField(String key, String label, String... codes) {
        this(key, label, Kind.CODE, 0, 0, List.of(codes));
    }

    RuleField(String key, String label, Kind kind, String... codes) {
        this(key, label, kind, 0, 0, List.of(codes));
    }

    RuleField(String key, String label, Kind kind, int min, int max, List<String> codes) {
        this.key = key;
        this.label = label;
        this.kind = kind;
        this.min = min;
        this.max = max;
        this.codes = codes;
    }

    static Optional<RuleField> of(String key) {
        return Arrays.stream(values()).filter(field -> field.key.equals(key)).findFirst();
    }

    /** 이 정보에 쓸 수 있는 값인지. 값은 JSON에 적힌 자바 값(정수, 문자열, 참·거짓)이다. */
    boolean accepts(Object value) {
        return switch (kind) {
            case NUMBER, CHILD_AGE, MEDIAN_PERCENT -> value instanceof Integer number && number >= min && number <= max;
            case CODE, ORDERED_CODE -> value instanceof String && codes.contains(value);
            case REGION -> value instanceof String code && code.matches("\\d{2}|\\d{5}") && code.equals(PolicyRegions.normalize(code));
            case YES_NO -> value instanceof Boolean;
        };
    }

    /** 범위(BETWEEN)의 앞 값이 뒤 값보다 크지 않은지. 두 값 모두 {@link #accepts}를 통과한 값이다. */
    boolean ordered(Object from, Object to) {
        return kind == Kind.ORDERED_CODE ? codes.indexOf(from) <= codes.indexOf(to) : (Integer) from <= (Integer) to;
    }

    String allowed() {
        return switch (kind) {
            case NUMBER, CHILD_AGE, MEDIAN_PERCENT -> min + "~" + max + " 사이 정수";
            case CODE, ORDERED_CODE -> String.join(", ", codes);
            case REGION -> "시·도 두 자리나 시·군·구 다섯 자리 코드(문자열)";
            case YES_NO -> "true, false";
        };
    }
}
