package com.example.benefit.domain.income.service;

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
import java.util.ArrayList;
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
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PolicyIncomeComparisonService {

    static final int MAX_POLICIES = 20;
    static final String U4_SENTENCE = "이 정책은 소득인정액 기준이라 입력하신 월소득으로는 판단할 수 없어요.";
    static final String U4_GUIDE = "복지로 모의계산으로 소득인정액을 확인해 보세요";
    static final String U3_SENTENCE = "공식 기준 확인 필요";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final PolicyRepository policyRepository;
    private final PolicyIncomeRuleRepository ruleRepository;
    private final MemberPolicyListReader memberPolicyListReader;
    private final MemberProfileReader memberProfileReader;
    private final MedianIncomeService medianIncomeService;

    /** 프로필 값으로 대조한다. policyIds가 없으면 관심 정책 전체. */
    public PolicyIncomeComparisonResponse compare(Long memberId, String rawPolicyIds) {
        return compare(memberId, IdListParameter.parse(rawPolicyIds, "policyIds", MAX_POLICIES),
                mine(memberProfileReader.read(memberId)), null);
    }

    /** 입력값으로 대조한다(저장하지 않는다). 넣지 않은 값은 프로필 값. */
    public PolicyIncomeComparisonResponse compare(Long memberId, PolicyIncomeComparisonRequest request) {
        Integer householdSize = request.householdSize();
        if (householdSize != null && (householdSize < 1 || householdSize > 10)) {
            throw ApiException.invalidField("householdSize", FieldErrorReason.RANGE, "가구원 수는 1~10명으로 입력해 주세요");
        }
        Mine profile = mine(memberProfileReader.read(memberId));
        Mine mine = new Mine(
                householdSize != null ? Optional.of(householdSize) : profile.householdSize(),
                request.monthlyIncome() != null ? Optional.of(IncomeAmount.fromRequest(request.monthlyIncome())) : profile.monthlyIncome(),
                profile.recognizedIncome(),
                request.kosafBracket() != null ? Optional.of(request.kosafBracket()) : profile.kosafBracket());
        List<Long> policyIds = request.policyIds() == null ? List.of() : request.policyIds().stream().distinct().toList();
        return compare(memberId, policyIds, mine, request.year());
    }

    private PolicyIncomeComparisonResponse compare(Long memberId, List<Long> policyIds, Mine mine, Integer year) {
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

        List<Item> items = new ArrayList<>();
        for (Long policyId : policyIds) {
            Policy policy = policies.get(policyId);
            List<PolicyIncomeRule> policyRules = rules.getOrDefault(policyId, List.of());
            if (policyRules.isEmpty()) {
                items.add(new Item(policyId, policy.getName(), IncomeBasisType.UNSPECIFIED, IncomeBasisType.UNSPECIFIED.getLabel(),
                        "등록된 소득 기준 없음", null, IncomeCheckResult.UNKNOWN, UnknownReason.U3_UNSTRUCTURED_RULE,
                        U3_SENTENCE, "공고 원문에서 소득 기준이 있는지 확인해 주세요", null, policy.getSourceUrl()));
                continue;
            }
            policyRules.forEach(rule -> items.add(evaluate(policy, rule, mine, year)));
        }
        return new PolicyIncomeComparisonResponse(items);
    }

    private Item evaluate(Policy policy, PolicyIncomeRule rule, Mine mine, Integer year) {
        Outcome outcome = switch (rule.getBasisType()) {
            case HOUSEHOLD_MONTHLY -> byRatio(rule, mine, mine.monthlyIncome(), "월소득", false, year);
            case RECOGNIZED_INCOME -> mine.recognizedIncome().isEmpty() && mine.monthlyIncome().isPresent()
                    ? Outcome.unknown(UnknownReason.U4_BASIS_MISMATCH, null, U4_SENTENCE, U4_GUIDE)
                    : byRatio(rule, mine, mine.recognizedIncome(), "소득인정액", true, year);
            case KOSAF_BRACKET -> byKosaf(rule, mine.kosafBracket());
            case HEALTH_INSURANCE -> Outcome.unknown(UnknownReason.U5_REFERENCE_MISSING, null,
                    "건강보험료 기준표가 아직 등록되지 않아 판단할 수 없어요.", "공고 원문에서 기준 보험료를 확인해 주세요");
            case PERSONAL_ANNUAL, ASSET -> Outcome.unknown(UnknownReason.U1_NO_USER_VALUE, null,
                    rule.getBasisType().getLabel() + " 정보가 없어 판단할 수 없어요.", "공고 원문에서 기준을 확인해 주세요");
            case UNSPECIFIED -> Outcome.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null, U3_SENTENCE,
                    "공고 원문에서 어떤 소득 기준인지 확인해 주세요");
        };
        return new Item(policy.getId(), policy.getName(), rule.getBasisType(), rule.getBasisType().getLabel(), rule.getCriterionText(),
                outcome.myValue(), outcome.result(), outcome.unknownReason(), outcome.sentence(), outcome.guide(),
                rule.getSourceExcerpt(), rule.getSourceUrl());
    }

    private Outcome byRatio(PolicyIncomeRule rule, Mine mine, Optional<IncomeAmount> income, String noun, boolean recognized,
                            Integer year) {
        if (rule.getMaxRatioPercent() == null) {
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
        String criterion = "기준중위소득 " + Won.percent(rule.getMaxRatioPercent()) + "% 이하";
        BigDecimal limit = BigDecimal.valueOf(median.get().amount()).multiply(rule.getMaxRatioPercent());
        boolean minWithin = BigDecimal.valueOf(income.get().min()).multiply(HUNDRED).compareTo(limit) <= 0;
        boolean maxWithin = BigDecimal.valueOf(income.get().max()).multiply(HUNDRED).compareTo(limit) <= 0;
        if (maxWithin) {
            return new Outcome(IncomeCheckResult.PASS, null, myValue,
                    "입력하신 " + noun + "이 이 정책 기준(" + criterion + ") 안에 있어요.", "소득 외 다른 조건도 원문에서 확인해 주세요");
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

    private static Outcome byKosaf(PolicyIncomeRule rule, Optional<KosafBracket> mine) {
        if (rule.getMaxKosafBracket() == null) {
            return Outcome.unknown(UnknownReason.U3_UNSTRUCTURED_RULE, null, U3_SENTENCE, "공고 원문에서 기준 구간을 확인해 주세요");
        }
        if (mine.isEmpty()) {
            return Outcome.unknown(UnknownReason.U1_NO_USER_VALUE, null, "학자금 지원구간을 몰라 판단할 수 없어요.",
                    "한국장학재단에서 학자금 지원구간을 확인해 보세요");
        }
        MyValue myValue = new MyValue(IncomeBasisType.KOSAF_BRACKET, "학자금 지원구간 " + kosafLabel(mine.get()), null);
        String criterion = kosafLabel(rule.getMaxKosafBracket()) + " 이하";
        return mine.get().ordinal() <= rule.getMaxKosafBracket().ordinal()
                ? new Outcome(IncomeCheckResult.PASS, null, myValue, "입력하신 지원구간이 이 정책 기준(" + criterion + ") 안에 있어요.",
                        "소득 외 다른 조건도 원문에서 확인해 주세요")
                : new Outcome(IncomeCheckResult.FAIL, null, myValue, "입력하신 지원구간이 이 정책 기준(" + criterion + ")보다 높아요.",
                        "구간이 바뀌었을 수 있으니 한국장학재단에서 다시 확인해 주세요");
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

    private static Mine mine(Optional<MemberProfile> profile) {
        return new Mine(
                profile.map(MemberProfile::householdSize).filter(size -> size >= 1 && size <= 10),
                profile.flatMap(found -> IncomeAmount.fromProfile(found.monthlyIncome())),
                profile.flatMap(found -> IncomeAmount.fromProfile(found.recognizedIncome())),
                profile.map(MemberProfile::kosafBracket));
    }

    private record Mine(Optional<Integer> householdSize, Optional<IncomeAmount> monthlyIncome,
                        Optional<IncomeAmount> recognizedIncome, Optional<KosafBracket> kosafBracket) {
    }

    private record Outcome(IncomeCheckResult result, UnknownReason unknownReason, MyValue myValue, String sentence, String guide) {

        static Outcome unknown(UnknownReason reason, MyValue myValue, String sentence, String guide) {
            return new Outcome(IncomeCheckResult.UNKNOWN, reason, myValue, sentence, guide);
        }
    }
}
