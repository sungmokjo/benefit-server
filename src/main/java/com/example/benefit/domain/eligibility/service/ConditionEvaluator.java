package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.collection.service.PolicyRegions;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 규칙 하나를 내 프로필과 비교한다(ELG-01). 판단할 수 없으면 오류 대신 UNKNOWN과 원인(U1~U5)을 준다.
 * 기준 종류가 다르면 억지로 환산하지 않는다(U4).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConditionEvaluator {

    /** 규칙 단위: 기준중위소득 대비 비율(%). 뒤에 연도가 붙으면(MEDIAN_PERCENT_2027) 그 연도 기준중위소득, 없으면 적용 중인 기준으로 본다. */
    public static final String MEDIAN_PERCENT = "MEDIAN_PERCENT";
    public static final String AGE = "age";
    public static final String SIGUNGU_CODE = "sigunguCode";
    public static final String HOUSEHOLD_SIZE = "householdSize";
    static final String HOUSEHOLD_TYPE = "householdType";
    static final String CHILD_COUNT = "childCount";
    /** 막내 자녀의 만 나이. 회원에게는 태어난 연월({@link #YOUNGEST_CHILD_BIRTH})로 묻는다. */
    static final String YOUNGEST_CHILD_AGE = "youngestChildAge";
    static final String YOUNGEST_CHILD_BIRTH = "youngestChildBirthYearMonth";
    static final String EMPLOYMENT_STATUS = "employmentStatus";
    /** 하는 일이나 준비하는 일(농어업·창업·예술 활동) */
    static final String WORK_FIELD = "workField";
    /** 기초생활수급·차상위 여부 */
    static final String WELFARE_STATUS = "welfareStatus";
    /** 본인이나 배우자의 임신·출산 상황(건강 정보) */
    static final String PREGNANCY_STATUS = "pregnancyStatus";
    public static final String MONTHLY_INCOME = "householdMonthlyIncome";
    public static final String RECOGNIZED_INCOME = "recognizedIncome";
    public static final String KOSAF_BRACKET = "kosafBracket";
    public static final String ENROLLMENT_STATUS = "enrollmentStatus";
    static final String SCHOOL_TYPE = "schoolType";
    static final String GRADE = "grade";
    /** 소득 조건으로 보는 프로필 필드(비교표 소득 칸). */
    public static final Set<String> INCOME_FIELDS = Set.of(MONTHLY_INCOME, RECOGNIZED_INCOME, KOSAF_BRACKET);

    static final String KOSAF_UNKNOWN_SENTENCE =
            "학자금 지원구간은 한국장학재단이 소득인정액으로 산정해요. 통지받은 구간이 없다면 신청 후 확인할 수 있어요.";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** 수급자와 차상위계층의 소득인정액 상한(기준중위소득 대비 %). */
    private static final BigDecimal WELFARE_INCOME_PERCENT = BigDecimal.valueOf(50);
    /** 수급 여부, 하는 일, 임신·출산 질문의 '해당 없음' */
    private static final String NONE = "NONE";
    private static final String GRANDPARENT = "GRANDPARENT";
    private static final String LIVELIHOOD_OR_MEDICAL = "LIVELIHOOD_OR_MEDICAL";
    public static final String MEDICAL_AID_SENTENCE =
            "소득은 이 기준보다 높지만, 의료급여는 소득과 관계없이 받는 경우도 있어요. 공식 공고에서 대상을 확인해 주세요.";
    /** 만 나이가 이 이상이면 조손가구가 키우는 손주로 보지 않는다 */
    private static final BigDecimal ADULT_AGE = BigDecimal.valueOf(19);
    private static final Pattern MEDIAN_UNIT = Pattern.compile(MEDIAN_PERCENT + "(?:_(\\d{4}))?");
    private static final Set<String> PREGNANT_OR_AFTER = Set.of("PREGNANT", "AFTER_BIRTH", "AFTER_LOSS");
    /** 학교 종류를 붙이는 재학 상태(재학·휴학·졸업 예정·졸업). */
    private static final Set<String> WITH_SCHOOL = Set.of("ENROLLED", "ON_LEAVE", "GRADUATING", "GRADUATED");
    /** 한 가구가 함께 해당할 수 있는 가구 형태(자녀가 둘인 한부모 등). 회원은 하나만 고를 수 있다. */
    private static final Set<String> OVERLAPPING_HOUSEHOLDS = Set.of("SINGLE_PARENT", "MULTI_CHILD", GRANDPARENT);
    /** 학년도 붙이는 재학 상태(아직 다니는 중). */
    private static final Set<String> WITH_GRADE = Set.of("ENROLLED", "ON_LEAVE", "GRADUATING");

    private final MedianIncomeService medianIncomeService;

    /** 규칙의 소득 기준(기준중위소득 N% 이하). 비율로 비교할 수 없는 규칙이면 empty. */
    public static Optional<MedianLimit> medianLimit(EligibilityRule rule) {
        Matcher unit = MEDIAN_UNIT.matcher(rule.getUnit() == null ? "" : rule.getUnit());
        if (!unit.matches() || rule.getRuleOperator() != RuleOperator.LTE) {
            return Optional.empty();
        }
        Integer year = unit.group(1) == null ? null : Integer.valueOf(unit.group(1));
        return values(rule).stream().findFirst().flatMap(ProfileAttributes::toNumber)
                .map(percent -> new MedianLimit(percent, year));
    }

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
            return unstructured(null); // 무엇을 입력해도 비교할 수 없으므로 보완 입력을 묻지 않는다
        }
        ProfileAttributes attributes = new ProfileAttributes(profile.attributes());
        return switch (field) {
            case AGE -> numeric(rule, attributes.age(today).map(BigDecimal::valueOf), age -> "만 " + age + "세",
                    ProfileAttributes.BIRTH_YEAR_MONTH, attributes.unansweredLabel(ProfileAttributes.BIRTH_YEAR_MONTH));
            case SIGUNGU_CODE -> region(rule, profile.sigunguCode());
            case HOUSEHOLD_SIZE -> numeric(rule, Optional.ofNullable(profile.householdSize()).map(BigDecimal::valueOf),
                    size -> size + "인 가구", HOUSEHOLD_SIZE, attributes.unansweredLabel(HOUSEHOLD_SIZE));
            case HOUSEHOLD_TYPE -> householdType(rule, attributes);
            case CHILD_COUNT -> numeric(rule, attributes.number(CHILD_COUNT),
                    count -> count.signum() == 0 ? "자녀 없음" : "자녀 " + count.toPlainString() + "명",
                    CHILD_COUNT, attributes.unansweredLabel(CHILD_COUNT));
            case YOUNGEST_CHILD_AGE -> youngestChildAge(rule, attributes, today);
            case MONTHLY_INCOME -> income(rule, profile, false);
            case RECOGNIZED_INCOME -> medianLimit(rule).flatMap(limit -> welfareWithin(limit.percent(), profile))
                    .map(welfare -> Evaluation.of(true, welfare)).orElseGet(() -> income(rule, profile, true));
            case WELFARE_STATUS -> welfareStatus(rule, profile, attributes);
            case KOSAF_BRACKET -> kosaf(rule, profile.kosafBracket(), attributes.unansweredLabel(KOSAF_BRACKET));
            case WORK_FIELD -> workField(rule, attributes);
            case PREGNANCY_STATUS -> pregnancyStatus(rule, attributes);
            default -> generic(rule, attributes);
        };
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

    /**
     * 자녀 나이. 회원은 막내가 태어난 연월만 알려 준다. 막내가 기준보다 나이가 많으면 다른 자녀도 모두 많지만,
     * 막내가 기준보다 어리면 위 자녀가 기준에 드는지 알 수 없다. 조손가구에는 키우는 손주의 나이로 본다.
     */
    private static Evaluation youngestChildAge(EligibilityRule rule, ProfileAttributes attributes, LocalDate today) {
        Optional<BigDecimal> children = attributes.number(CHILD_COUNT);
        if (children.filter(count -> count.signum() == 0).isPresent()) {
            return Evaluation.of(false, "자녀 없음");
        }
        Optional<BigDecimal> age = attributes.ageOf(YOUNGEST_CHILD_BIRTH, today).map(BigDecimal::valueOf);
        if (age.isEmpty()) {
            // 자녀가 없는 회원에게 자녀의 생일부터 묻지 않는다
            String field = children.isEmpty() ? CHILD_COUNT : YOUNGEST_CHILD_BIRTH;
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, attributes.unansweredLabel(field), null, field);
        }
        String myValue = "막내 만 " + age.get().toPlainString() + "세";
        List<BigDecimal> bounds = values(rule).stream().flatMap(value -> ProfileAttributes.toNumber(value).stream()).toList();
        boolean between = rule.getRuleOperator() == RuleOperator.BETWEEN && bounds.size() == 2;
        if (!between && !(rule.getRuleOperator() == RuleOperator.LTE && bounds.size() == 1)) {
            return unstructured(myValue);
        }
        // 조손가구가 답한 어른은 손주가 아니라 자기 자녀다. 키우는 손주의 나이로 다시 답할 수 있게 묻는다
        if (age.get().compareTo(ADULT_AGE) >= 0 && age.get().compareTo(bounds.getLast()) > 0
                && attributes.text(HOUSEHOLD_TYPE).filter(GRANDPARENT::equals).isPresent()) {
            return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, myValue,
                    "손주를 키우고 있다면 막내 손주가 태어난 연월로 답해 주세요. 손주의 나이로 다시 확인해요.", YOUNGEST_CHILD_BIRTH);
        }
        boolean onlyChild = children.filter(count -> count.compareTo(BigDecimal.ONE) == 0).isPresent();
        if (between && age.get().compareTo(bounds.getFirst()) < 0 && !onlyChild) {
            return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, myValue,
                    "막내는 기준보다 어려요. 다른 자녀가 이 나이에 해당하는지 공식 공고에서 확인해 주세요.", null);
        }
        return Evaluation.of(age.get().compareTo(bounds.getLast()) <= 0
                && (!between || age.get().compareTo(bounds.getFirst()) >= 0), myValue);
    }

    /**
     * 기초생활수급·차상위 여부. 답하지 않았어도 소득인정액이 기준중위소득 50%를 넘으면 주거·교육급여 수급자도 차상위계층도 아니므로 묻지 않는다.
     * 의료급여는 의사상자·이재민·입양 아동처럼 소득을 보지 않고도 받으므로, 의료급여를 받는 사람도 되는 조건은 소득으로 정하지 않는다.
     */
    private Evaluation welfareStatus(EligibilityRule rule, MemberProfile profile, ProfileAttributes attributes) {
        Evaluation evaluation = generic(rule, attributes);
        if (evaluation.missingField() == null || values(rule).contains(LIVELIHOOD_OR_MEDICAL)) {
            return evaluation;
        }
        Integer householdSize = profile.householdSize();
        return IncomeAmount.fromProfile(profile.recognizedIncome())
                .filter(income -> householdSize != null && householdSize >= 1 && householdSize <= 10)
                .flatMap(income -> medianIncomeService.findCurrent(householdSize)
                        .filter(median -> BigDecimal.valueOf(income.min()).multiply(HUNDRED)
                                .compareTo(BigDecimal.valueOf(median.amount()).multiply(WELFARE_INCOME_PERCENT)) > 0)
                        .map(median -> Evaluation.of(false, "소득인정액 기준중위소득 약 " + percentOf(income, median.amount()))))
                .orElse(evaluation);
    }

    /**
     * 하는 일이나 준비하는 일. 자영업이라고 답했으면 사업을 하는 것은 이미 안다.
     * 하나만 고르는 질문이라 다른 일을 골랐으면 이 일도 같이 하는지 알 수 없다.
     */
    private static Evaluation workField(EligibilityRule rule, ProfileAttributes attributes) {
        if (values(rule).contains("BUSINESS")
                && attributes.text(EMPLOYMENT_STATUS).filter("SELF_EMPLOYED"::equals).isPresent()) {
            return Evaluation.of(true, ValueLabels.summary(List.of("SELF_EMPLOYED")));
        }
        Evaluation evaluation = generic(rule, attributes);
        if (evaluation.result() == RuleResult.FAIL && attributes.text(WORK_FIELD).filter(NONE::equals).isEmpty()) {
            return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, evaluation.myValueSummary(),
                    "고른 일 말고 이 일도 함께 하고 있다면 공식 공고에서 확인해 주세요.", null);
        }
        return evaluation;
    }

    /**
     * 임신·출산 상황. 임신부는 곧 출산하고, 임신했을 때 쓴 돈을 출산한 뒤에 청구하는 정책도 있다. 출산을 돕는 정책에는 유산·사산도 함께
     * 지원하는 것이 많다. 그래서 임신했거나 출산·유산·사산한 회원은 규칙에 적은 값과 달라도 미충족으로 단정하지 않는다.
     */
    private static Evaluation pregnancyStatus(EligibilityRule rule, ProfileAttributes attributes) {
        Evaluation evaluation = generic(rule, attributes);
        if (evaluation.result() == RuleResult.FAIL
                && attributes.text(PREGNANCY_STATUS).filter(PREGNANT_OR_AFTER::contains).isPresent()) {
            return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, evaluation.myValueSummary(),
                    "임신·출산·유산·사산과 그 시기에 따라 신청할 수 있는지가 달라요. 공식 공고에서 확인해 주세요.", null);
        }
        return evaluation;
    }

    /**
     * 소득인정액을 모르는 수급자·차상위계층은 기준중위소득 50% 이하로 본다. 소득 비교(API-033)도 같은 답을 내야 해서 함께 쓴다.
     *
     * @param maxPercent 조건이 정한 상한(기준중위소득 대비 %)
     * @return 조건에 드는 수급 자격 이름. 소득인정액을 입력했거나 이걸로 가를 수 없는 조건이면 empty
     */
    public static Optional<String> welfareWithin(BigDecimal maxPercent, MemberProfile profile) {
        if (IncomeAmount.fromProfile(profile.recognizedIncome()).isPresent() || maxPercent.compareTo(WELFARE_INCOME_PERCENT) < 0) {
            return Optional.empty();
        }
        return new ProfileAttributes(profile.attributes()).text(WELFARE_STATUS).filter(status -> !NONE.equals(status))
                .map(status -> ValueLabels.summary(List.of(status)));
    }

    /**
     * 소득이 조건을 넘어도 미충족이라고 할 수 없는지. 기준중위소득 50% 이하 조건은 '기초생활수급자'를 옮긴 것인데, 의료급여는 소득을 보지 않고도
     * 받는다. 그래서 생계·의료급여를 받는다고 답한 회원은 소득으로 빼지 않는다. 소득 비교(API-033)도 함께 쓴다.
     */
    public static boolean medicalAidRegardlessOfIncome(BigDecimal maxPercent, MemberProfile profile) {
        return maxPercent.compareTo(WELFARE_INCOME_PERCENT) <= 0
                && new ProfileAttributes(profile.attributes()).text(WELFARE_STATUS).filter(LIVELIHOOD_OR_MEDICAL::equals).isPresent();
    }

    /**
     * 지역 코드(규칙 값 '11'이면 서울 전체, '11440'이면 마포구). 정책 대상 지역과 같은 방법으로 맞춘다({@link ResidenceCondition#match}).
     * 시·도까지만 입력해 시·군·구 규칙에 드는지 가를 수 없으면 확인 필요다.
     */
    private static Evaluation region(EligibilityRule rule, String sigunguCode) {
        String mine = PolicyRegions.normalize(sigunguCode);
        if (mine == null) {
            return Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, "입력 안 함", null, SIGUNGU_CODE);
        }
        String myValue = ResidenceCondition.label(mine);
        List<String> targets = values(rule).stream().map(PolicyRegions::normalize).toList();
        if (targets.isEmpty() || targets.stream().anyMatch(Objects::isNull)) {
            return unstructured(myValue);
        }
        List<RuleResult> matches = targets.stream().map(target -> ResidenceCondition.match(target, mine)).toList();
        boolean inside = matches.contains(RuleResult.PASS);
        boolean undecided = !inside && matches.contains(RuleResult.UNKNOWN);
        return switch (rule.getRuleOperator()) {
            case EQ, IN, NE, NOT_IN -> undecided
                    ? Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, myValue,
                            "일부 시·군·구만 해당하는 조건이에요. 사는 시·군·구를 자세히 입력하면 다시 확인해요.", SIGUNGU_CODE)
                    : Evaluation.of(inside == (rule.getRuleOperator() == RuleOperator.EQ
                            || rule.getRuleOperator() == RuleOperator.IN), myValue);
            default -> unstructured(myValue);
        };
    }

    /** 소득 비율 기준(기준중위소득 N% 이하). 구간 입력이 기준선에 걸치면 U2, 기준값이 없으면 U5. */
    private Evaluation income(EligibilityRule rule, MemberProfile profile, boolean recognized) {
        String field = recognized ? RECOGNIZED_INCOME : MONTHLY_INCOME;
        Optional<MedianLimit> medianLimit = medianLimit(rule);
        if (medianLimit.isEmpty()) {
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
        Integer year = medianLimit.get().year();
        Optional<MedianIncome> median = year == null
                ? medianIncomeService.findCurrent(householdSize)
                : medianIncomeService.findForYear(year, householdSize);
        if (median.isEmpty()) {
            log.warn("[ops-alert] 기준중위소득이 등록되지 않아 판정을 보류했어요: unit={}, householdSize={}, ruleId={}",
                    rule.getUnit(), householdSize, rule.getId());
            return Evaluation.unknown(UnknownReason.U5_REFERENCE_MISSING, null, null, null);
        }
        long medianAmount = median.get().amount();
        String myValue = (recognized ? "소득인정액 " : "") + "기준중위소득 약 " + percentOf(income.get(), medianAmount);
        BigDecimal limit = BigDecimal.valueOf(medianAmount).multiply(medianLimit.get().percent());
        if (BigDecimal.valueOf(income.get().max()).multiply(HUNDRED).compareTo(limit) <= 0) {
            return Evaluation.of(true, myValue);
        }
        if (BigDecimal.valueOf(income.get().min()).multiply(HUNDRED).compareTo(limit) > 0) {
            if (recognized && medicalAidRegardlessOfIncome(medianLimit.get().percent(), profile)) {
                return Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, myValue, MEDICAL_AID_SENTENCE, null);
            }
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

    /**
     * 가구 형태. 회원은 하나만 고르지만 자녀가 둘인 한부모처럼 함께 해당할 수 있고, 한부모가족 지원은 조손가족도 받는 일이 많다.
     * 그래서 겹칠 수 있는 다른 형태로 답했으면 미충족으로 끊지 않고 확인 필요로 둔다.
     */
    private static Evaluation householdType(EligibilityRule rule, ProfileAttributes attributes) {
        Evaluation evaluation = generic(rule, attributes);
        boolean mayOverlap = evaluation.result() == RuleResult.FAIL
                && attributes.text(HOUSEHOLD_TYPE).filter(OVERLAPPING_HOUSEHOLDS::contains).isPresent()
                && values(rule).stream().anyMatch(OVERLAPPING_HOUSEHOLDS::contains);
        return mayOverlap ? Evaluation.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, evaluation.myValueSummary(),
                "가구 형태는 하나만 고를 수 있어 이 조건에도 해당하는지 알 수 없어요. 공식 공고에서 기준을 확인해 주세요.", null) : evaluation;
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
     * @param percent 기준중위소득 대비 상한(%)
     * @param year    규칙이 정한 기준중위소득 연도. 없으면 null(적용 중인 기준)
     */
    public record MedianLimit(BigDecimal percent, Integer year) {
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

        /** 지금 회원에게 물을 수 없는 항목이면 보완 입력을 청하지 않는다. */
        Evaluation askingOnly(Set<String> askableFields) {
            return missingField == null || askableFields.contains(missingField) ? this : withoutMissingField();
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
                Map.entry("ONE_PERSON", "1인 가구"),
                Map.entry("SINGLE_PARENT", "한부모 가구"),
                Map.entry("MULTI_CHILD", "다자녀 가구"),
                Map.entry("GRANDPARENT", "조손 가구"),
                Map.entry("GENERAL", "일반 가구"),
                Map.entry("FARMING", "농업·어업·임업"),
                Map.entry("BUSINESS", "사업·창업"),
                Map.entry("ART", "예술 활동"),
                Map.entry("LIVELIHOOD_OR_MEDICAL", "생계·의료급여 수급자"),
                Map.entry("HOUSING_OR_EDUCATION", "주거·교육급여 수급자"),
                Map.entry("NEAR_POOR", "차상위계층"),
                Map.entry("PREGNANT", "임신 중"),
                Map.entry("AFTER_BIRTH", "출산한 지 1년 이내"),
                Map.entry("AFTER_LOSS", "유산·사산한 지 1년 이내"),
                Map.entry("PREPARING", "임신 준비 중"),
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
