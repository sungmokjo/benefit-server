package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.income.service.IncomeAmount;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import com.example.benefit.domain.referencevalue.dto.MedianIncome;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.domain.referencevalue.service.MedianIncomeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * 규칙 하나를 내 프로필과 비교한다(ELG-01). 판단할 수 없으면 오류 대신 UNKNOWN과 원인(U1~U5)을 준다.
 * 기준 종류가 다르면 억지로 환산하지 않는다(U4).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConditionEvaluator {

    public static final String MEDIAN_PERCENT = "MEDIAN_PERCENT";
    public static final String AGE = "age";
    static final String SIGUNGU_CODE = "sigunguCode";
    static final String HOUSEHOLD_SIZE = "householdSize";
    static final String MONTHLY_INCOME = "householdMonthlyIncome";
    static final String RECOGNIZED_INCOME = "recognizedIncome";
    static final String KOSAF_BRACKET = "kosafBracket";
    static final String ENROLLMENT_STATUS = "enrollmentStatus";
    static final String SCHOOL_TYPE = "schoolType";
    static final String GRADE = "grade";
    /** 소득 조건으로 보는 프로필 필드(비교표 소득 칸). */
    public static final Set<String> INCOME_FIELDS = Set.of(MONTHLY_INCOME, RECOGNIZED_INCOME, KOSAF_BRACKET);

    static final String KOSAF_UNKNOWN_SENTENCE =
            "학자금 지원구간은 한국장학재단이 소득인정액으로 산정해요. 통지받은 구간이 없다면 신청 후 확인할 수 있어요.";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** 학교 종류를 붙이는 재학 상태(재학·휴학·졸업 예정·졸업). */
    private static final Set<String> WITH_SCHOOL = Set.of("ENROLLED", "ON_LEAVE", "GRADUATING", "GRADUATED");
    /** 학년도 붙이는 재학 상태(아직 다니는 중). */
    private static final Set<String> WITH_GRADE = Set.of("ENROLLED", "ON_LEAVE", "GRADUATING");

    private final MedianIncomeService medianIncomeService;

    public Evaluation evaluate(EligibilityRule rule, MemberProfile profile, LocalDate today) {
        Evaluation evaluation = evaluateRule(rule, profile, today);
        return evaluation.missingField() != null && declined(profile, evaluation.missingField())
                ? evaluation.withoutMissingField() : evaluation;
    }

    /** '응답 안 함'으로 답한 항목인지. 다시 묻지 않는다(ONB-04). */
    private static boolean declined(MemberProfile profile, String field) {
        return switch (field) {
            case MONTHLY_INCOME -> declined(profile.monthlyIncome());
            case RECOGNIZED_INCOME -> declined(profile.recognizedIncome());
            default -> AmountAnswer.Mode.DECLINED.name().equals(profile.attributes().get(field));
        };
    }

    private static boolean declined(AmountAnswer answer) {
        return answer != null && answer.mode() == AmountAnswer.Mode.DECLINED;
    }

    private Evaluation evaluateRule(EligibilityRule rule, MemberProfile profile, LocalDate today) {
        String field = rule.getProfileField();
        if (rule.getRuleOperator() == RuleOperator.UNSTRUCTURED) {
            return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null, null, inputField(field));
        }
        ProfileAttributes attributes = new ProfileAttributes(profile.attributes());
        return switch (field) {
            case AGE -> numeric(rule, attributes.age(today).map(BigDecimal::valueOf), age -> "만 " + age + "세",
                    ProfileAttributes.BIRTH_YEAR_MONTH, attributes.unansweredLabel(ProfileAttributes.BIRTH_YEAR_MONTH));
            case SIGUNGU_CODE -> region(rule, profile.sigunguCode());
            case HOUSEHOLD_SIZE -> numeric(rule, Optional.ofNullable(profile.householdSize()).map(BigDecimal::valueOf),
                    size -> size + "인 가구", HOUSEHOLD_SIZE, attributes.unansweredLabel(HOUSEHOLD_SIZE));
            case MONTHLY_INCOME -> income(rule, profile, false);
            case RECOGNIZED_INCOME -> income(rule, profile, true);
            case KOSAF_BRACKET -> kosaf(rule, profile.kosafBracket(), attributes.unansweredLabel(KOSAF_BRACKET));
            default -> generic(rule, attributes);
        };
    }

    /** 보완 입력을 받을 프로필 필드. 나이는 출생연월로 받는다. */
    static String inputField(String ruleField) {
        return AGE.equals(ruleField) ? ProfileAttributes.BIRTH_YEAR_MONTH : ruleField;
    }

    private Evaluation numeric(EligibilityRule rule, Optional<BigDecimal> actual, Function<BigDecimal, String> summary,
                               String inputField, String unansweredLabel) {
        if (actual.isEmpty()) {
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, unansweredLabel, null, inputField);
        }
        String myValue = summary.apply(actual.get());
        return compare(rule, List.of(actual.get().toPlainString()), ConditionEvaluator::sameNumber, true)
                .map(matched -> Evaluation.of(matched, myValue))
                .orElseGet(() -> Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, myValue, null, null));
    }

    /** 지역 코드는 앞자리로 맞춘다(규칙 값 '11'이면 서울 전체, '11440'이면 마포구). */
    private Evaluation region(EligibilityRule rule, String sigunguCode) {
        if (sigunguCode == null || sigunguCode.isBlank()) {
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, "입력 안 함", null, SIGUNGU_CODE);
        }
        String myValue = "입력한 거주지(" + sigunguCode + ")";
        List<String> codes = values(rule);
        boolean matched = codes.stream().anyMatch(sigunguCode::startsWith);
        return switch (rule.getRuleOperator()) {
            case EQ, IN -> codes.isEmpty() ? unstructured(myValue) : Evaluation.of(matched, myValue);
            case NE, NOT_IN -> codes.isEmpty() ? unstructured(myValue) : Evaluation.of(!matched, myValue);
            default -> unstructured(myValue);
        };
    }

    /** 소득 비율 기준(기준중위소득 N% 이하). 구간 입력이 기준선에 걸치면 U2, 기준값이 없으면 U5. */
    private Evaluation income(EligibilityRule rule, MemberProfile profile, boolean recognized) {
        String field = recognized ? RECOGNIZED_INCOME : MONTHLY_INCOME;
        Optional<BigDecimal> ratio = values(rule).stream().findFirst().flatMap(ProfileAttributes::toNumber);
        if (!MEDIAN_PERCENT.equals(rule.getUnit()) || rule.getRuleOperator() != RuleOperator.LTE || ratio.isEmpty()) {
            return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null, null, null);
        }
        Optional<IncomeAmount> monthly = IncomeAmount.fromProfile(profile.monthlyIncome());
        Optional<IncomeAmount> income = recognized ? IncomeAmount.fromProfile(profile.recognizedIncome()) : monthly;
        if (recognized && income.isEmpty() && monthly.isPresent()) {
            return Evaluation.unknown(UnknownReason.U4_BASIS_MISMATCH, "월소득만 입력함", null, RECOGNIZED_INCOME);
        }
        if (income.isEmpty()) {
            AmountAnswer answer = recognized ? profile.recognizedIncome() : profile.monthlyIncome();
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, unansweredLabel(answer), null, field);
        }
        Integer householdSize = profile.householdSize();
        if (householdSize == null || householdSize < 1 || householdSize > 10) {
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, null,
                    "가구원 수를 입력하지 않아 판단할 수 없어요. 내 정보에 입력하면 다시 확인해요.", HOUSEHOLD_SIZE);
        }
        Optional<MedianIncome> median = medianIncomeService.findCurrent(householdSize);
        if (median.isEmpty()) {
            log.warn("[ops-alert] 기준중위소득이 등록되지 않아 판정을 보류했어요: householdSize={}, ruleId={}", householdSize, rule.getId());
            return Evaluation.unknown(UnknownReason.U5_REFERENCE_MISSING, null, null, null);
        }
        long medianAmount = median.get().amount();
        String myValue = (recognized ? "소득인정액 " : "") + "기준중위소득 약 " + percentOf(income.get(), medianAmount);
        BigDecimal limit = BigDecimal.valueOf(medianAmount).multiply(ratio.get());
        if (BigDecimal.valueOf(income.get().max()).multiply(HUNDRED).compareTo(limit) <= 0) {
            return Evaluation.of(true, myValue);
        }
        if (BigDecimal.valueOf(income.get().min()).multiply(HUNDRED).compareTo(limit) > 0) {
            return Evaluation.of(false, myValue);
        }
        return Evaluation.unknown(UnknownReason.U2_RANGE_BOUNDARY, myValue, null, field);
    }

    private static Evaluation kosaf(EligibilityRule rule, KosafBracket mine, String unansweredLabel) {
        if (mine == null) {
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, unansweredLabel, KOSAF_UNKNOWN_SENTENCE, KOSAF_BRACKET);
        }
        String myValue = "학자금 지원구간 " + kosafLabel(mine);
        List<KosafBracket> brackets = new ArrayList<>();
        for (String value : values(rule)) {
            try {
                brackets.add(KosafBracket.valueOf(value));
            } catch (IllegalArgumentException e) {
                return unstructured(myValue);
            }
        }
        if (brackets.isEmpty()) {
            return unstructured(myValue);
        }
        int my = mine.ordinal();
        int first = brackets.getFirst().ordinal();
        return switch (rule.getRuleOperator()) {
            case EQ, IN -> Evaluation.of(brackets.contains(mine), myValue);
            case NE, NOT_IN -> Evaluation.of(!brackets.contains(mine), myValue);
            case LTE -> Evaluation.of(my <= first, myValue);
            case GTE -> Evaluation.of(my >= first, myValue);
            case BETWEEN -> brackets.size() == 2
                    ? Evaluation.of(my >= first && my <= brackets.get(1).ordinal(), myValue)
                    : unstructured(myValue);
            case UNSTRUCTURED -> unstructured(myValue);
        };
    }

    /** 그 밖의 프로필 항목(재학 상태, 취업 상태, 혼인 상태, 무주택 여부 등). 다중 선택 값은 하나라도 맞으면 일치. */
    private static Evaluation generic(EligibilityRule rule, ProfileAttributes attributes) {
        String field = rule.getProfileField();
        Optional<Object> actual = attributes.value(field);
        if (actual.isEmpty()) {
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, attributes.unansweredLabel(field), null, field);
        }
        List<String> actualValues = actual.get() instanceof Collection<?> collection
                ? collection.stream().map(Object::toString).map(String::strip).toList()
                : List.of(actual.get().toString().strip());
        String myValue = ENROLLMENT_STATUS.equals(field) ? enrollmentSummary(actualValues, attributes)
                : ValueLabels.summary(actualValues);
        return compare(rule, actualValues, ConditionEvaluator::sameValue, false)
                .map(matched -> Evaluation.of(matched, myValue))
                .orElseGet(() -> unstructured(myValue));
    }

    /**
     * 재학 상태 앞에 학교 종류와 학년을 붙인다("4년제 대학 3학년 재학"). 상황 입력 화면처럼
     * 학교 종류는 졸업까지, 학년은 아직 다니는 중일 때만 붙이고, '기타' 학교는 붙이지 않는다.
     */
    private static String enrollmentSummary(List<String> statuses, ProfileAttributes attributes) {
        List<String> parts = new ArrayList<>();
        if (statuses.stream().anyMatch(WITH_SCHOOL::contains)) {
            attributes.text(SCHOOL_TYPE)
                    .filter(type -> !"OTHER".equals(type))
                    .flatMap(ValueLabels::label)
                    .ifPresent(parts::add);
        }
        if (statuses.stream().anyMatch(WITH_GRADE::contains)) {
            attributes.number(GRADE).flatMap(ConditionEvaluator::gradeLabel).ifPresent(parts::add);
        }
        parts.add(ValueLabels.summary(statuses));
        return String.join(" ", parts);
    }

    /** 학년 문구: 1~4는 "3학년", 5 이상은 "5학년 이상"(상황 입력 선택지). */
    private static Optional<String> gradeLabel(BigDecimal grade) {
        if (grade.signum() <= 0 || grade.stripTrailingZeros().scale() > 0) {
            return Optional.empty();
        }
        return Optional.of(grade.intValue() >= 5 ? "5학년 이상" : grade.intValue() + "학년");
    }

    /**
     * 규칙 연산자로 비교한다. 비교할 수 없는 값(숫자가 아닌 값의 대소 비교 등)이면 empty.
     *
     * @param numericOnly 같음 비교도 숫자로만 할지
     */
    private static Optional<Boolean> compare(EligibilityRule rule, List<String> actualValues,
                                             BiPredicate<String, String> same, boolean numericOnly) {
        List<String> expected = values(rule);
        if (expected.isEmpty()) {
            return Optional.empty();
        }
        if (numericOnly && expected.stream().anyMatch(value -> ProfileAttributes.toNumber(value).isEmpty())) {
            return Optional.empty();
        }
        boolean anyEqual = actualValues.stream().anyMatch(actual -> expected.stream().anyMatch(value -> same.test(actual, value)));
        return switch (rule.getRuleOperator()) {
            case EQ, IN -> Optional.of(anyEqual);
            case NE, NOT_IN -> Optional.of(!anyEqual);
            case GTE, LTE, BETWEEN -> compareNumbers(rule.getRuleOperator(), actualValues, expected);
            case UNSTRUCTURED -> Optional.empty();
        };
    }

    private static Optional<Boolean> compareNumbers(RuleOperator operator, List<String> actualValues, List<String> expected) {
        if (actualValues.size() != 1) {
            return Optional.empty();
        }
        Optional<BigDecimal> actual = ProfileAttributes.toNumber(actualValues.getFirst());
        List<Optional<BigDecimal>> bounds = expected.stream().map(ProfileAttributes::toNumber).toList();
        if (actual.isEmpty() || bounds.stream().anyMatch(Optional::isEmpty)) {
            return Optional.empty();
        }
        BigDecimal value = actual.get();
        BigDecimal first = bounds.getFirst().get();
        return switch (operator) {
            case GTE -> Optional.of(value.compareTo(first) >= 0);
            case LTE -> Optional.of(value.compareTo(first) <= 0);
            case BETWEEN -> bounds.size() == 2
                    ? Optional.of(value.compareTo(first) >= 0 && value.compareTo(bounds.get(1).get()) <= 0)
                    : Optional.empty();
            default -> Optional.empty();
        };
    }

    private static boolean sameNumber(String actual, String expected) {
        Optional<BigDecimal> left = ProfileAttributes.toNumber(actual);
        Optional<BigDecimal> right = ProfileAttributes.toNumber(expected);
        return left.isPresent() && right.isPresent() && left.get().compareTo(right.get()) == 0;
    }

    private static boolean sameValue(String actual, String expected) {
        if (sameNumber(actual, expected)) {
            return true;
        }
        boolean booleans = isBoolean(actual) && isBoolean(expected);
        return booleans ? actual.equalsIgnoreCase(expected) : actual.equals(expected);
    }

    private static boolean isBoolean(String value) {
        return value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false");
    }

    private static List<String> values(EligibilityRule rule) {
        if (rule.getRuleValue() == null || rule.getRuleValue().isBlank()) {
            return List.of();
        }
        return Arrays.stream(rule.getRuleValue().split(",")).map(String::strip).filter(value -> !value.isEmpty()).toList();
    }

    private static Evaluation unstructured(String myValue) {
        return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, myValue, null, null);
    }

    /** 정확한 금액 대신 기준중위소득 대비 비율로 요약한다. */
    private static String percentOf(IncomeAmount income, long medianAmount) {
        String min = percent(income.min(), medianAmount);
        if (income.openEnded()) {
            return min + "% 이상";
        }
        return income.exact() ? min + "%" : min + "~" + percent(income.max(), medianAmount) + "%";
    }

    private static String percent(long amount, long medianAmount) {
        return BigDecimal.valueOf(amount).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(medianAmount), 0, RoundingMode.HALF_UP)
                .toPlainString();
    }

    private static String unansweredLabel(AmountAnswer answer) {
        if (answer == null || answer.mode() == null) {
            return "입력 안 함";
        }
        return ProfileAttributes.labelOf(answer.mode().name());
    }

    private static String kosafLabel(KosafBracket bracket) {
        return switch (bracket) {
            case GA -> "가구간";
            case NA -> "나구간";
            case DA -> "다구간";
            case RA -> "라구간";
            case MA -> "마구간";
        };
    }

    /**
     * 조건 하나의 평가 결과.
     *
     * @param explanation  UNKNOWN 문장에 쓸 설명. null이면 원인별 기본 문구
     * @param missingField 보완 입력을 받을 프로필 필드(U1·U2·U4). 입력으로 풀 수 없거나 '응답 안 함'으로 답했으면 null
     */
    public record Evaluation(RuleResult result, UnknownReason unknownReason, String myValueSummary,
                             String explanation, String missingField) {

        static Evaluation of(boolean matched, String myValueSummary) {
            return new Evaluation(matched ? RuleResult.PASS : RuleResult.FAIL, null, myValueSummary, null, null);
        }

        static Evaluation unknown(UnknownReason reason, String myValueSummary, String explanation, String missingField) {
            return new Evaluation(RuleResult.UNKNOWN, reason, myValueSummary, explanation, missingField);
        }

        Evaluation withoutMissingField() {
            return new Evaluation(result, unknownReason, myValueSummary, explanation, null);
        }
    }

    /** 프로필 코드값의 표시 문구. 모르는 코드는 그대로 보여준다. */
    static final class ValueLabels {

        private static final Map<String, String> LABELS = Map.ofEntries(
                Map.entry("ENROLLED", "재학"),
                Map.entry("ON_LEAVE", "휴학"),
                Map.entry("GRADUATING", "졸업 예정"),
                Map.entry("GRADUATED", "졸업"),
                Map.entry("NOT_ENROLLED", "재학 안 함"),
                Map.entry("NONE", "해당 없음"),
                Map.entry("HIGH_SCHOOL", "고등학교"),
                Map.entry("JUNIOR_COLLEGE", "전문대학"),
                Map.entry("UNIVERSITY", "4년제 대학"),
                Map.entry("GRADUATE_SCHOOL", "대학원"),
                Map.entry("CYBER_UNIVERSITY", "사이버·방송통신대"),
                Map.entry("OTHER", "기타"),
                Map.entry("EMPLOYED", "재직"),
                Map.entry("SEEKING", "구직 중"),
                Map.entry("NOT_SEEKING", "구직 안 함"),
                Map.entry("SELF_EMPLOYED", "자영업"),
                Map.entry("SINGLE", "미혼"),
                Map.entry("MARRIED", "기혼"),
                Map.entry("MONTHLY_RENT", "월세"),
                Map.entry("JEONSE", "전세"),
                Map.entry("OWNED", "자가"),
                Map.entry("WITH_PARENTS", "부모님과 함께 거주"),
                Map.entry("DORMITORY", "기숙사"),
                Map.entry("RENT_FREE", "무상 거주"),
                Map.entry("MALE", "남성"),
                Map.entry("FEMALE", "여성"),
                Map.entry("true", "예"),
                Map.entry("false", "아니요"));

        private ValueLabels() {
        }

        static String summary(List<String> values) {
            return String.join(", ", values.stream().map(value -> LABELS.getOrDefault(value, value)).toList());
        }

        /** 표시 문구가 정해진 코드만. */
        static Optional<String> label(String code) {
            return Optional.ofNullable(LABELS.get(code));
        }
    }
}
