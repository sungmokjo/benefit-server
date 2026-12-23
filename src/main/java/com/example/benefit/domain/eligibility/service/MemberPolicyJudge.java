package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityChange;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.repository.EligibilityChangeRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 회원 정보를 모아 정책을 판정하고 결과를 user_policy_match에 남긴다(상세 조회·판정 작업 공용).
 * 이전 판정과 상태가 달라졌으면 변경 이력(eligibility_changes)도 남긴다.
 * 검수된 규칙이 없어 판정하지 않은 정책은 결과를 남기지 않고, 예전 결과가 있으면 지운다.
 */
@Component
@RequiredArgsConstructor
public class MemberPolicyJudge {

    private static final MemberProfile EMPTY_PROFILE = new MemberProfile(null, Map.of());
    /** eligibility_changes.reason_sentence 길이. */
    static final int REASON_MAX_LENGTH = 500;

    private final MemberProfileReader memberProfileReader;
    private final MemberPolicyListReader memberPolicyListReader;
    private final EligibilityQueryRepository queryRepository;
    private final EligibilityEngine engine;
    private final PolicyMatchRepository matchRepository;
    private final EligibilityChangeRepository changeRepository;
    private final JsonMapper jsonMapper;

    /** 판정에 쓸 회원 정보: 프로필, 수령·신청 중인 정책과 중복 수혜 제한 관계로 묶인 정책, 지금 판정 상태. */
    public MemberContext context(Long memberId) {
        MemberProfile profile = memberProfileReader.read(memberId).orElse(EMPTY_PROFILE);
        Set<Long> tracked = memberPolicyListReader.trackedPolicies(memberId).stream()
                .map(TrackedPolicy::policyId)
                .collect(Collectors.toSet());
        return new MemberContext(memberId, profile, queryRepository.findRestrictedPartners(tracked),
                Map.copyOf(matchRepository.findStatuses(memberId)));
    }

    /** @param trigger 다시 판정한 계기(변경 이력에 남긴다) */
    public Judgment judgeAndSave(MemberContext context, Policy policy, List<EligibilityRule> rules, LocalDateTime now,
                                 String trigger) {
        Judgment judgment = engine.judge(policy, rules, context.profile(),
                context.duplicateRestrictedPolicyIds().contains(policy.getId()), now);
        MatchStatus previous = context.previousStatuses().get(policy.getId());
        if (!judgment.judged()) {
            if (previous != null) {
                matchRepository.deleteByMemberIdAndPolicyId(context.memberId(), policy.getId());
            }
            return judgment;
        }
        matchRepository.save(PolicyMatch.of(context.memberId(), policy.getId(), judgment.status(),
                jsonMapper.writeValueAsString(judgment.reasons()), judgment.missingFields(), judgment.ruleVersion(),
                judgment.ruleRecheck(), now));
        if (previous != null && previous != judgment.status()) {
            changeRepository.save(EligibilityChange.of(context.memberId(), policy.getId(), previous, judgment.status(),
                    changeReason(judgment), trigger, now));
        }
        return judgment;
    }

    /**
     * 바뀐 상태를 만든 조건 문장. 조건 때문에 정해지는 상태에만 붙인다:
     * 해당하지 않음은 미충족 핵심 조건(없으면 미충족 조건), 일부 조건 미충족은 미충족 조건, 추가 정보 확인 필요는 확인 필요 조건.
     * 모집 예정·신청 기간 종료·신청 가능성 높음 등은 상태 자체가 이유라 null.
     */
    static String changeReason(Judgment judgment) {
        List<Predicate<EligibilityReason>> causes = switch (judgment.status()) {
            case NOT_ELIGIBLE -> List.of(
                    reason -> reason.result() == RuleResult.FAIL && reason.conditionType() == ConditionType.CORE,
                    reason -> reason.result() == RuleResult.FAIL);
            case PARTIAL -> List.of(reason -> reason.result() == RuleResult.FAIL);
            case NEEDS_INFO -> List.of(reason -> reason.result() == RuleResult.UNKNOWN);
            default -> List.of();
        };
        return causes.stream()
                .flatMap(cause -> judgment.reasons().stream().filter(cause))
                .map(EligibilityReason::sentence)
                .filter(Objects::nonNull)
                .findFirst()
                .map(sentence -> sentence.length() > REASON_MAX_LENGTH ? sentence.substring(0, REASON_MAX_LENGTH) : sentence)
                .orElse(null);
    }

    /**
     * @param previousStatuses 이번 판정 전의 정책별 상태(처음 판정하는 정책은 없음)
     */
    public record MemberContext(Long memberId, MemberProfile profile, Set<Long> duplicateRestrictedPolicyIds,
                                Map<Long, MatchStatus> previousStatuses) {
    }
}
