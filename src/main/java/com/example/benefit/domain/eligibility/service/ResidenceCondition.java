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

import java.util.List;
import java.util.Optional;

/**
 * 정책 대상 지역 조건(ELG-01). 원천이 준 대상 지역(policies.region_code, 수집 DAT-01)과 내 거주지를 비교하는 핵심 조건이다.
 * <ul>
 *     <li>전국(null) 정책이거나 검수된 규칙에 거주지 조건이 있으면 쓰지 않는다(검수된 규칙이 우선).</li>
 *     <li>시·도가 다르면 미충족. 같은 시·도면 정책이 시·도 전역일 때 충족이고, 한 시·군·구일 때는 그 시·군·구(안의 일반구 포함)만 충족이다.</li>
 *     <li>거주지를 입력하지 않았거나 시·도까지만 입력해 시·군·구 정책을 가를 수 없으면 확인 필요(U1)이고 거주지를 묻는다.</li>
 * </ul>
 * 검수된 규칙이 없는 정책도 이 조건을 못 맞추면 대상 아님으로 판정한다. 지역이 맞는 것만으로는 판정하지 않는다.
 */
final class ResidenceCondition {

    static final String CONDITION_NAME = "거주 지역";

    private ResidenceCondition() {
    }

    /** 이 정책에 쓸 거주 지역 조건의 평가. 조건이 없으면(전국 정책, 검수된 거주지 규칙 있음) empty */
    static Optional<Evaluation> evaluate(Policy policy, List<EligibilityRule> rules, MemberProfile profile) {
        boolean reviewed = rules.stream().anyMatch(rule -> ConditionEvaluator.SIGUNGU_CODE.equals(rule.getProfileField()));
        return reviewed ? Optional.empty() : evaluate(policy.getRegionCode(), profile.sigunguCode());
    }

    static Optional<Evaluation> evaluate(String policyRegion, String memberRegion) {
        String target = PolicyRegions.normalize(policyRegion);
        if (target == null) {
            return Optional.empty();
        }
        String mine = PolicyRegions.normalize(memberRegion);
        if (mine == null) {
            return Optional.of(Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, "입력 안 함", null,
                    ConditionEvaluator.SIGUNGU_CODE));
        }
        String myValue = label(mine);
        return Optional.of(switch (match(target, mine)) {
            case PASS -> Evaluation.of(true, myValue);
            case FAIL -> Evaluation.of(false, myValue);
            case UNKNOWN -> Evaluation.unknown(UnknownReason.U1_NO_USER_VALUE, myValue,
                    area(target) + "만 대상이에요. 사는 시·군·구를 자세히 입력하면 다시 확인해요.",
                    ConditionEvaluator.SIGUNGU_CODE);
        });
    }

    static EligibilityReason reason(Policy policy, Evaluation evaluation) {
        String criterion = area(PolicyRegions.normalize(policy.getRegionCode())) + " 거주";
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
        // 일반구가 있는 시는 끝자리가 0이고 그 구들은 앞 네 자리가 같다(수원시 41110 ⊃ 장안구 41111).
        if (target.endsWith("0") && mine.startsWith(target.substring(0, 4))) {
            return RuleResult.PASS;
        }
        if (mine.endsWith("0") && target.startsWith(mine.substring(0, 4))) {
            return RuleResult.UNKNOWN; // 시까지만 입력했는데 정책은 그 시의 한 구
        }
        return RuleResult.FAIL;
    }

    /** 내 거주지 표시: 시·도는 이름, 시·군·구는 이름표(API-014)가 아직 없어 시·도 이름과 코드. */
    private static String label(String code) {
        String sido = PolicyRegions.sidoName(code);
        return code.length() == 2 ? sido : sido + "(" + code + ")";
    }

    /** 정책 대상 지역 표시: 시·도 전역은 이름, 한 시·군·구는 '시·도 일부 지역(코드)'. */
    private static String area(String target) {
        String sido = PolicyRegions.sidoName(target);
        return target.length() == 2 ? sido : sido + " 일부 지역(" + target + ")";
    }
}
