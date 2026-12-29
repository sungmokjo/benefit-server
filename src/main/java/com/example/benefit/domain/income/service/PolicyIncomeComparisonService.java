package com.example.benefit.domain.income.service;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.Evaluation;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.MedianLimit;
import com.example.benefit.domain.income.dto.IncomeBasisType;
import com.example.benefit.domain.income.dto.IncomeCheckResult;
import com.example.benefit.domain.income.dto.PolicyIncomeComparisonRequest;
import com.example.benefit.domain.income.dto.PolicyIncomeComparisonResponse;
import com.example.benefit.domain.income.dto.PolicyIncomeComparisonResponse.Item;
import com.example.benefit.domain.income.dto.PolicyIncomeComparisonResponse.MyValue;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.income.entity.PolicyIncomeRule;
import com.example.benefit.domain.income.repository.PolicyIncomeRuleRepository;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.domain.referencevalue.dto.MedianIncome;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.domain.referencevalue.service.MedianIncomeService;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.web.IdListParameter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 정책별 소득 기준과 내 소득 대조(INC-02, API-033). 기준 종류가 다르면 억지로 환산하지 않고 '판단 불가'로 둔다.
 * 소득 조건 하나만 본 결과이며 자격 판정이 아니다.
 * 기준은 정규화한 소득 기준(policy_income_rules)이 있으면 그것을, 없으면 자격 판정에 쓰는 승인된 규칙의 소득 조건을 쓴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PolicyIncomeComparisonService {

    static final int MAX_POLICIES = 20;
    static final String U4_SENTENCE = "이 정책은 소득인정액 기준이라 입력하신 월소득으로는 판단할 수 없어요.";
    static final String U4_GUIDE = "복지로 모의계산으로 소득인정액을 확인해 보세요";
    static final String U3_SENTENCE = "공식 기준 확인 필요";
    static final String CHECK_OTHERS_GUIDE = "소득 외 다른 조건도 원문에서 확인해 주세요";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final MemberProfile NO_PROFILE = new MemberProfile(null, Map.of());

    private final PolicyRepository policyRepository;
    private final PolicyIncomeRuleRepository ruleRepository;
    private final EligibilityRuleRepository eligibilityRuleRepository;
    private final ConditionEvaluator evaluator;
    private final MemberPolicyListReader memberPolicyListReader;
    private final MemberProfileReader memberProfileReader;
    private final MedianIncomeService medianIncomeService;
    private final Clock clock;

    /** 프로필 값으로 대조한다. policyIds가 없으면 관심 정책 전체. */
    public PolicyIncomeComparisonResponse compare(Long memberId, String rawPolicyIds) {
        return compare(memberId, IdListParameter.parse(rawPolicyIds, "policyIds", MAX_POLICIES),
                memberProfileReader.read(memberId).orElse(NO_PROFILE), null);
    }

    /** 입력값으로 대조한다(저장하지 않는다). 넣지 않은 값은 프로필 값. */
    public PolicyIncomeComparisonResponse compare(Long memberId, PolicyIncomeComparisonRequest request) {
        Integer householdSize = request.householdSize();
        if (householdSize != null && (householdSize < 1 || householdSize > 10)) {
            throw ApiException.invalidField("householdSize", FieldErrorReason.RANGE, "가구원 수는 1~10명으로 입력해 주세요");
        }
        if (request.monthlyIncome() != null) {
            IncomeAmount.fromRequest(request.monthlyIncome()); // 계산할 수 없는 입력이면 여기서 오류를 낸다
        }
        MemberProfile saved = memberProfileReader.read(memberId).orElse(NO_PROFILE);
        MemberProfile mine = new MemberProfile(saved.sigunguCode(), saved.attributes(),
                householdSize != null ? householdSize : saved.householdSize(),
                request.monthlyIncome() != null ? request.monthlyIncome() : saved.monthlyIncome(),
                saved.recognizedIncome(),
                request.kosafBracket() != null ? request.kosafBracket() : saved.kosafBracket());
        List<Long> policyIds = request.policyIds() == null ? List.of() : request.policyIds().stream().distinct().toList();
        return compare(memberId, policyIds, mine, request.year());
    }

    private PolicyIncomeComparisonResponse compare(Long memberId, List<Long> policyIds, MemberProfile profile, Integer year) {
        if (policyIds.isEmpty()) {
            policyIds = memberPolicyListReader.favoritePolicyIds(memberId).stream().limit(MAX_POLICIES).toList();
        }
        if (policyIds.isEmpty()) {
            return new PolicyIncomeComparisonResponse(List.of());
        }
        Map<Long, Policy> policies = policyRepository.findByIdIn(policyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
        if (policies.size() != policyIds.size()) {
            throw new ApiException(ErrorCode.POLICY_NOT_FOUND);
        }
        Map<Long, List<PolicyIncomeRule>> rules = ruleRepository.findByPolicyIds(policyIds).stream()
                .collect(Collectors.groupingBy(PolicyIncomeRule::getPolicyId));
        Map<Long, List<EligibilityRule>> judgementRules = eligibilityRuleRepository.findApproved(policyIds);
        Mine mine = mine(profile, year, LocalDate.now(clock));

        List<Item> items = new ArrayList<>();
        for (Long policyId : policyIds) {
            Policy policy = policies.get(policyId);
            List<PolicyIncomeRule> policyRules = rules.getOrDefault(policyId, List.of());
            if (policyRules.isEmpty()) {
                items.addAll(byJudgementRules(policy, judgementRules.getOrDefault(policyId, List.of()), mine));
                continue;
            }
            policyRules.stream().map(Criterion::of)
                    .forEach(criterion -> items.add(item(policy, criterion, evaluate(criterion, mine))));
        }
        return new PolicyIncomeComparisonResponse(items);
    }

    /**
     * 자격 판정에 쓰는 승인된 규칙의 소득 조건으로 대조한다. 규칙이 하나도 없으면 기준을 모르는 것이고,
     * 규칙은 있는데 소득 조건이 없으면 소득 기준이 없는 정책이다(비교표와 같다).
     */
    private List<Item> byJudgementRules(Policy policy, List<EligibilityRule> rules, Mine mine) {
        if (rules.isEmpty()) {
            return List.of(item(policy, Criterion.none("등록된 소득 기준 없음"), Outcome.unknown(UnknownReason.U3_UNSTRUCTURED_RULE,
                    null, U3_SENTENCE, "공고 원문에서 소득 기준이 있는지 확인해 주세요")));
        }
        List<EligibilityRule> incomeRules = rules.stream().filter(PolicyIncomeComparisonService::isIncome).toList();
        if (incomeRules.isEmpty()) {
            return List.of(item(policy, Criterion.none("소득 기준 없음"), new Outcome(IncomeCheckResult.PASS, null, null,
                    "이 정책의 조건에는 소득 기준이 없어요.", CHECK_OTHERS_GUIDE)));
        }
        return incomeRules.stream()
                .map(rule -> item(policy, Criterion.of(rule), withAlternatives(rule, evaluate(rule, mine), rules, mine)))
                .toList();
    }

    private static boolean isIncome(EligibilityRule rule) {
        return ConditionEvaluator.INCOME_FIELDS.contains(rule.getProfileField());
    }

    private Outcome evaluate(EligibilityRule rule, Mine mine) {
        Criterion criterion = Criterion.of(rule);
        // 지원구간은 '이하' 말고 범위나 여러 구간으로도 적을 수 있어, 그때는 판정과 같은 계산을 쓴다
        return criterion.basisType() == IncomeBasisType.KOSAF_BRACKET && criterion.maxKosafBracket() == null
                ? byKosafRule(evaluator.evaluate(rule, mine.profile(), mine.today()), mine.kosafBracket())
                : evaluate(criterion, mine);
    }

    /**
     * 소득 조건이 다른 조건과 '또는'으로 묶였으면 묶음 전체의 결과를 따른다. 소득이 기준을 넘어도 다른 조건으로 충족했거나
     * 충족할 수 있으면 미충족이 아니다.
     */
    private Outcome withAlternatives(EligibilityRule rule, Outcome income, List<EligibilityRule> rules, Mine mine) {
        if (rule.getGroupLogic() != GroupLogic.OR || income.result() == IncomeCheckResult.PASS) {
            return income;
        }
        UnknownReason unknownReason = null;
        List<String> undecided = new ArrayList<>();
        for (EligibilityRule other : rules) {
            if (other == rule || other.getGroupNo() != rule.getGroupNo()) {
                continue;
            }
            IncomeCheckResult result;
            UnknownReason reason;
            if (isIncome(other)) {
                Outcome outcome = evaluate(other, mine);
                result = outcome.result();
                reason = outcome.unknownReason();
            } else {
                Evaluation evaluation = evaluator.evaluate(other, mine.profile(), mine.today());
                result = toCheckResult(evaluation.result());
                reason = evaluation.unknownReason();
            }
            if (result == IncomeCheckResult.PASS) {
                return new Outcome(IncomeCheckResult.PASS, null, income.myValue(), "소득 대신 '" + other.getConditionName()
                        + "' 조건에 맞아 이 소득 기준은 보지 않아도 돼요.", CHECK_OTHERS_GUIDE);
            }
            if (result == IncomeCheckResult.UNKNOWN) {
                undecided.add("'" + other.getConditionName() + "'");
                unknownReason = unknownReason == null ? reason : unknownReason;
            }
        }
        if (undecided.isEmpty() || income.result() == IncomeCheckResult.UNKNOWN) {
            return income;
        }
        return Outcome.unknown(unknownReason, income.myValue(), "소득은 이 기준에 맞지 않지만 " + String.join(", ", undecided)
                + " 조건으로 충족할 수 있어 확인이 필요해요.", "내 정보와 공고 원문에서 다른 조건을 확인해 주세요");
    }

    private static IncomeCheckResult toCheckResult(RuleResult result) {
        return switch (result) {
            case PASS -> IncomeCheckResult.PASS;
            case FAIL -> IncomeCheckResult.FAIL;
            case UNKNOWN -> IncomeCheckResult.UNKNOWN;
        };
    }

    private Outcome evaluate(Criterion rule, Mine mine) {
        Integer year = rule.year() != null ? rule.year() : mine.year();
        return switch (rule.basisType()) {
            case HOUSEHOLD_MONTHLY -> byRatio(rule, mine, mine.monthlyIncome(), "월소득", false, year);
            case RECOGNIZED_INCOME -> byWelfare(rule, mine).orElseGet(() ->
                    mine.recognizedIncome().isEmpty() && mine.monthlyIncome().isPresent()
                            ? Outcome.unknown(UnknownReason.U4_BASIS_MISMATCH, null, U4_SENTENCE, U4_GUIDE)
                            : byRatio(rule, mine, mine.recognizedIncome(), "소득인정액", true, year));
            case KOSAF_BRACKET -> byKosaf(rule, mine.kosafBracket());
            case HEALTH_INSURANCE -> Outcome.unknown(UnknownReason.U5_REFERENCE_MISSING, null,
                    "건강보험료 기준표가 아직 등록되지 않아 판단할 수 없어요.", "공고 원문에서 기준 보험료를 확인해 주세요");
            case PERSONAL_ANNUAL, ASSET -> Outcome.unknown(UnknownReason.U1_NO_USER_VALUE, null,
                    rule.basisType().getLabel() + " 정보가 없어 판단할 수 없어요.", "공고 원문에서 기준을 확인해 주세요");
            case UNSPECIFIED -> Outcome.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null, U3_SENTENCE,
                    "공고 원문에서 어떤 소득 기준인지 확인해 주세요");
        };
    }

    private static Item item(Policy policy, Criterion rule, Outcome outcome) {
        return new Item(policy.getId(), policy.getName(), rule.basisType(), rule.basisLabel(), rule.criterionText(),
                outcome.myValue(), outcome.result(), outcome.unknownReason(), outcome.sentence(), outcome.guide(),
                rule.sourceExcerpt(), rule.sourceUrl() != null ? rule.sourceUrl() : policy.getSourceUrl());
    }

    /** 소득인정액을 몰라도 수급자·차상위계층이면 기준에 드는 경우 */
    private static Optional<Outcome> byWelfare(Criterion rule, Mine mine) {
        return Optional.ofNullable(rule.maxRatioPercent())
                .flatMap(percent -> ConditionEvaluator.welfareWithin(percent, mine.profile()))
                .map(welfare -> new Outcome(IncomeCheckResult.PASS, null,
                        new MyValue(IncomeBasisType.RECOGNIZED_INCOME, welfare, null),
                        "답하신 수급 여부로 보면 소득인정액이 이 정책 기준(기준중위소득 " + Won.percent(rule.maxRatioPercent()) + "% 이하) 안에 있어요.",
                        CHECK_OTHERS_GUIDE));
    }

    private Outcome byRatio(Criterion rule, Mine mine, Optional<IncomeAmount> income, String noun, boolean recognized,
                            Integer year) {
        if (rule.maxRatioPercent() == null) {
            return Outcome.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null, U3_SENTENCE, "공고 원문에서 기준 금액을 확인해 주세요");
        }
        if (income.isEmpty()) {
            return Outcome.unknown(UnknownReason.U1_NO_USER_VALUE, null, noun + "을 입력하지 않아 판단할 수 없어요.",
                    recognized ? U4_GUIDE : "가구 월소득을 입력해 주세요");
        }
        IncomeBasisType basisType = recognized ? IncomeBasisType.RECOGNIZED_INCOME : IncomeBasisType.HOUSEHOLD_MONTHLY;
        String display = (recognized ? "소득인정액 " : "") + Won.monthly(income.get());
        MyValue myValue = new MyValue(basisType, display, null);
        if (mine.householdSize().isEmpty()) {
            return Outcome.unknown(UnknownReason.U1_NO_USER_VALUE, myValue, "가구원 수를 입력하지 않아 판단할 수 없어요.",
                    "가구원 수를 입력해 주세요");
        }
        Optional<MedianIncome> median = year == null
                ? medianIncomeService.findCurrent(mine.householdSize().get())
                : medianIncomeService.findForYear(year, mine.householdSize().get());
        if (median.isEmpty()) {
            return Outcome.unknown(UnknownReason.U5_REFERENCE_MISSING, myValue, "기준중위소득이 등록되지 않아 판단할 수 없어요.",
                    "공고 원문에서 기준 금액을 확인해 주세요");
        }
        myValue = new MyValue(basisType, display, IncomeRatioService.ratio(income.get().applied(), median.get().amount()));
        String criterion = "기준중위소득 " + Won.percent(rule.maxRatioPercent()) + "% 이하";
        BigDecimal limit = BigDecimal.valueOf(median.get().amount()).multiply(rule.maxRatioPercent());
        boolean minWithin = BigDecimal.valueOf(income.get().min()).multiply(HUNDRED).compareTo(limit) <= 0;
        boolean maxWithin = BigDecimal.valueOf(income.get().max()).multiply(HUNDRED).compareTo(limit) <= 0;
        if (maxWithin) {
            return new Outcome(IncomeCheckResult.PASS, null, myValue,
                    "입력하신 " + noun + "이 이 정책 기준(" + criterion + ") 안에 있어요.", CHECK_OTHERS_GUIDE);
        }
        if (!minWithin && recognized && ConditionEvaluator.medicalAidRegardlessOfIncome(rule.maxRatioPercent(), mine.profile())) {
            return Outcome.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, myValue, ConditionEvaluator.MEDICAL_AID_SENTENCE,
                    "공고 원문에서 의료급여 수급자도 대상인지 확인해 주세요");
        }
        if (!minWithin) {
            return new Outcome(IncomeCheckResult.FAIL, null, myValue,
                    "입력하신 " + noun + "이 이 정책 기준(" + criterion + ")보다 높아요.", "소득 계산 방식이 다를 수 있으니 원문을 확인해 주세요");
        }
        long threshold = limit.divide(HUNDRED, 0, RoundingMode.FLOOR).longValueExact();
        return Outcome.unknown(UnknownReason.U2_RANGE_BOUNDARY, myValue,
                "입력하신 소득 구간이 기준선(월 " + Won.format(threshold) + ")에 걸쳐 있어 판단할 수 없어요.",
                "정확한 금액을 입력하면 다시 확인할 수 있어요");
    }

    private static Outcome byKosaf(Criterion rule, Optional<KosafBracket> mine) {
        if (rule.maxKosafBracket() == null) {
            return Outcome.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null, U3_SENTENCE, "공고 원문에서 기준 구간을 확인해 주세요");
        }
        if (mine.isEmpty()) {
            return noKosafBracket();
        }
        MyValue myValue = kosafValue(mine.get());
        String criterion = kosafLabel(rule.maxKosafBracket()) + " 이하";
        return mine.get().ordinal() <= rule.maxKosafBracket().ordinal()
                ? new Outcome(IncomeCheckResult.PASS, null, myValue, "입력하신 지원구간이 이 정책 기준(" + criterion + ") 안에 있어요.",
                        CHECK_OTHERS_GUIDE)
                : new Outcome(IncomeCheckResult.FAIL, null, myValue, "입력하신 지원구간이 이 정책 기준(" + criterion + ")보다 높아요.",
                        "구간이 바뀌었을 수 있으니 한국장학재단에서 다시 확인해 주세요");
    }

    /** '이하'가 아닌 지원구간 기준(범위, 여러 구간). 판정 결과를 문장으로 옮긴다. */
    private static Outcome byKosafRule(Evaluation evaluation, Optional<KosafBracket> mine) {
        if (mine.isEmpty()) {
            return noKosafBracket();
        }
        MyValue myValue = kosafValue(mine.get());
        return switch (evaluation.result()) {
            case PASS -> new Outcome(IncomeCheckResult.PASS, null, myValue, "입력하신 지원구간이 이 정책 기준 안에 있어요.", CHECK_OTHERS_GUIDE);
            case FAIL -> new Outcome(IncomeCheckResult.FAIL, null, myValue, "입력하신 지원구간이 이 정책 기준에 맞지 않아요.",
                    "구간이 바뀌었을 수 있으니 한국장학재단에서 다시 확인해 주세요");
            case UNKNOWN -> Outcome.unknown(evaluation.unknownReason(), myValue, U3_SENTENCE, "공고 원문에서 기준 구간을 확인해 주세요");
        };
    }

    private static Outcome noKosafBracket() {
        return Outcome.unknown(UnknownReason.U1_NO_USER_VALUE, null, "학자금 지원구간을 몰라 판단할 수 없어요.",
                "한국장학재단에서 학자금 지원구간을 확인해 보세요");
    }

    private static MyValue kosafValue(KosafBracket mine) {
        return new MyValue(IncomeBasisType.KOSAF_BRACKET, "학자금 지원구간 " + kosafLabel(mine), null);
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

    private static Mine mine(MemberProfile profile, Integer year, LocalDate today) {
        return new Mine(profile, year, today,
                Optional.ofNullable(profile.householdSize()).filter(size -> size >= 1 && size <= 10),
                IncomeAmount.fromProfile(profile.monthlyIncome()),
                IncomeAmount.fromProfile(profile.recognizedIncome()),
                Optional.ofNullable(profile.kosafBracket()));
    }

    /**
     * 대조할 소득 기준 한 줄.
     *
     * @param year 기준이 정한 기준중위소득 연도. 없으면 요청한 연도나 적용 중인 기준
     */
    private record Criterion(IncomeBasisType basisType, String basisLabel, String criterionText, BigDecimal maxRatioPercent,
                             KosafBracket maxKosafBracket, Integer year, String sourceExcerpt, String sourceUrl) {

        static Criterion none(String text) {
            return new Criterion(IncomeBasisType.UNSPECIFIED, IncomeBasisType.UNSPECIFIED.getLabel(), text, null, null, null, null, null);
        }

        static Criterion of(PolicyIncomeRule rule) {
            return new Criterion(rule.getBasisType(), rule.getBasisType().getLabel(), rule.getCriterionText(), rule.getMaxRatioPercent(),
                    rule.getMaxKosafBracket(), null, rule.getSourceExcerpt(), rule.getSourceUrl());
        }

        /** 자격 규칙의 소득 조건. 비교할 수 없는 조건이면 종류를 단정하지 않고 규칙에 적힌 조건 이름을 보여준다. */
        static Criterion of(EligibilityRule rule) {
            boolean kosaf = ConditionEvaluator.KOSAF_BRACKET.equals(rule.getProfileField());
            Optional<MedianLimit> limit = ConditionEvaluator.medianLimit(rule);
            if (rule.getRuleOperator() == RuleOperator.UNSTRUCTURED || (!kosaf && limit.isEmpty())) {
                return new Criterion(IncomeBasisType.UNSPECIFIED, rule.getConditionName(), rule.getCriterionText(), null, null, null,
                        rule.getSourceExcerpt(), rule.getSourceUrl());
            }
            IncomeBasisType basisType = kosaf ? IncomeBasisType.KOSAF_BRACKET
                    : ConditionEvaluator.RECOGNIZED_INCOME.equals(rule.getProfileField())
                            ? IncomeBasisType.RECOGNIZED_INCOME : IncomeBasisType.HOUSEHOLD_MONTHLY;
            return new Criterion(basisType, basisType.getLabel(), rule.getCriterionText(),
                    limit.map(MedianLimit::percent).orElse(null), kosaf ? maxKosafBracket(rule) : null,
                    limit.map(MedianLimit::year).orElse(null), rule.getSourceExcerpt(), rule.getSourceUrl());
        }

        /** '이하'로 적힌 지원구간. 다른 방법으로 적혔거나 없는 구간이면 null */
        private static KosafBracket maxKosafBracket(EligibilityRule rule) {
            return rule.getRuleOperator() != RuleOperator.LTE ? null : Arrays.stream(KosafBracket.values())
                    .filter(bracket -> bracket.name().equals(rule.getRuleValue())).findFirst().orElse(null);
        }
    }

    /**
     * 대조할 내 값(입력값이 있으면 프로필에 덮어쓴 값).
     *
     * @param year 요청한 기준중위소득 연도. 없으면 null
     */
    private record Mine(MemberProfile profile, Integer year, LocalDate today, Optional<Integer> householdSize,
                        Optional<IncomeAmount> monthlyIncome, Optional<IncomeAmount> recognizedIncome,
                        Optional<KosafBracket> kosafBracket) {
    }

    private record Outcome(IncomeCheckResult result, UnknownReason unknownReason, MyValue myValue, String sentence, String guide) {

        static Outcome unknown(UnknownReason reason, MyValue myValue, String sentence, String guide) {
            return new Outcome(IncomeCheckResult.UNKNOWN, reason, myValue, sentence, guide);
        }
    }
}
