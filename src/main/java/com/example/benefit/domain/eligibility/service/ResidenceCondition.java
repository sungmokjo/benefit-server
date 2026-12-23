package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.Evaluation;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.profile.dto.MemberProfile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 정책 대상 지역 조건(ELG-01). 원천이 준 대상 지역(수집 DAT-01)과 내 거주지를 비교하는 핵심 조건이다.
 * 대상 지역은 policies.region_codes(대상 지역 전체)가 있으면 그것, 없으면 policies.region_code다.
 * <ul>
 *     <li>전국(null) 정책이거나 검수된 규칙에 거주지 조건이 있으면 쓰지 않는다(검수된 규칙이 우선).</li>
 *     <li>시·도가 다르면 미충족. 같은 시·도면 정책이 시·도 전역일 때 충족이고, 한 시·군·구일 때는 그 시·군·구(안의 일반구 포함)만 충족이다.</li>
 *     <li>대상 지역이 여럿이면 그중 한 곳에 살면 충족이고, 모두 아니면 미충족이다.</li>
 *     <li>거주지를 입력하지 않았거나 시·도까지만 입력해 시·군·구 정책을 가를 수 없으면 확인 필요(U1)이고 거주지를 묻는다.</li>
 * </ul>
 * 검수된 규칙이 없는 정책도 이 조건을 못 맞추면 대상 아님으로 판정한다. 지역이 맞는 것만으로는 판정하지 않는다.
 */
final class ResidenceCondition {

    static final String CONDITION_NAME = "거주 지역";
    /** 대상 지역이 이보다 많으면 앞의 몇 곳만 이름을 보여 준다. */
    private static final int MAX_NAMES = 5;
    private static final int SHORT_NAMES = 3;

    private ResidenceCondition() {
    }

    /** 이 정책에 쓸 거주 지역 조건의 평가. 조건이 없으면(전국 정책, 검수된 거주지 규칙 있음) empty */
    static Optional<Evaluation> evaluate(Policy policy, List<EligibilityRule> rules, MemberProfile profile) {
        boolean reviewed = rules.stream().anyMatch(rule -> ConditionEvaluator.SIGUNGU_CODE.equals(rule.getProfileField()));
        return reviewed ? Optional.empty() : evaluate(targets(policy), profile.sigunguCode());
    }

    private static String targets(Policy policy) {
        return policy.getRegionCodes() != null ? policy.getRegionCodes() : policy.getRegionCode();
    }

    /** policyRegions는 쉼표로 이은 대상 지역 코드(하나여도 된다) */
    static Optional<Evaluation> evaluate(String policyRegions, String memberRegion) {
        List<String> targets = PolicyRegions.normalizeAll(policyRegions);
        if (targets.isEmpty()) {
            return Optional.empty();
        }
        String mine = PolicyRegions.normalize(memberRegion);
        if (mine == null) {
            return Optional.of(Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, "입력 안 함", null,
                    ConditionEvaluator.SIGUNGU_CODE));
        }
        String myValue = label(mine);
        Set<RuleResult> results = targets.stream().map(target -> match(target, mine)).collect(Collectors.toSet());
        if (results.contains(RuleResult.PASS)) {
            return Optional.of(Evaluation.of(true, myValue));
        }
        if (results.contains(RuleResult.UNKNOWN)) {
            return Optional.of(Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, myValue,
                    area(policyRegions) + "만 대상이에요. 사는 시·군·구를 자세히 입력하면 다시 확인해요.",
                    ConditionEvaluator.SIGUNGU_CODE));
        }
        return Optional.of(Evaluation.of(false, myValue));
    }

    static EligibilityReason reason(Policy policy, Evaluation evaluation) {
        String criterion = area(targets(policy)) + " 거주";
        return new EligibilityReason(CONDITION_NAME, ConditionType.CORE, evaluation.result(), evaluation.unknownReason(),
                evaluation.myValueSummary(), criterion, EligibilityEngine.sentence(CONDITION_NAME, criterion, evaluation),
                null, policy.getSourceUrl());
    }

    /** 정책 지역(target)에 내 거주지(mine)가 드는지. 둘 다 {@link PolicyRegions#normalize}로 맞춘 코드다. */
    static RuleResult match(String target, String mine) {
        if (!mine.startsWith(target.substring(0, 2))) {
            return RuleResult.FAIL;
        }
        if (target.length() == 2 || target.equals(mine)) {
            return RuleResult.PASS;
        }
        if (mine.length() == 2) {
            return RuleResult.UNKNOWN; // 시·도까지만 입력
        }
        if (PolicyRegions.isDistrictOf(mine, target)) {
            return RuleResult.PASS; // 수원시 정책, 장안구 주민
        }
        if (PolicyRegions.isDistrictOf(target, mine)) {
            return RuleResult.UNKNOWN; // 시까지만 입력했는데 정책은 그 시의 한 구
        }
        return RuleResult.FAIL;
    }

    /** 내 거주지 표시: 시·도와 시·군·구 이름. 이름을 모르는 코드면 시·도 이름과 코드 */
    private static String label(String code) {
        return code.length() == 2 || PolicyRegions.sigunguName(code) != null ? area(code)
                : PolicyRegions.sidoName(code) + "(" + code + ")";
    }

    /** 정책 대상 지역 표시: '서울특별시 마포구', '전남광주통합특별시 동구·서구, 제주특별자치도', '… 등 22곳' */
    static String area(String policyRegions) {
        List<String> targets = PolicyRegions.normalizeAll(policyRegions);
        boolean shorten = targets.size() > MAX_NAMES;
        Map<String, List<String>> names = new LinkedHashMap<>();
        for (String target : shorten ? targets.subList(0, SHORT_NAMES) : targets) {
            List<String> sigungu = names.computeIfAbsent(PolicyRegions.sidoName(target), sido -> new ArrayList<>());
            if (target.length() == 5) {
                String name = PolicyRegions.sigunguName(target);
                sigungu.add(name != null ? name : "일부 지역(" + target + ")");
            }
        }
        String area = names.entrySet().stream()
                .map(entry -> entry.getValue().isEmpty() ? entry.getKey()
                        : entry.getKey() + " " + String.join("·", entry.getValue()))
                .collect(Collectors.joining(", "));
        return shorten ? area + " 등 " + targets.size() + "곳" : area;
    }
}
