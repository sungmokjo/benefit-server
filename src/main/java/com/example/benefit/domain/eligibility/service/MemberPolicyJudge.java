package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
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
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** 회원 정보를 모아 정책을 판정하고 결과를 user_policy_match에 남긴다(상세 조회·판정 작업 공용). */
@Component
@RequiredArgsConstructor
public class MemberPolicyJudge {

    private static final MemberProfile EMPTY_PROFILE = new MemberProfile(null, Map.of());

    private final MemberProfileReader memberProfileReader;
    private final MemberPolicyListReader memberPolicyListReader;
    private final EligibilityQueryRepository queryRepository;
    private final EligibilityEngine engine;
    private final PolicyMatchRepository matchRepository;
    private final JsonMapper jsonMapper;

    /** 판정에 쓸 회원 정보: 프로필, 수령·신청 중인 정책과 중복 수혜 제한 관계로 묶인 정책. */
    public MemberContext context(Long memberId) {
        MemberProfile profile = memberProfileReader.read(memberId).orElse(EMPTY_PROFILE);
        Set<Long> tracked = memberPolicyListReader.trackedPolicies(memberId).stream()
                .map(TrackedPolicy::policyId)
                .collect(Collectors.toSet());
        return new MemberContext(memberId, profile, queryRepository.findRestrictedPartners(tracked));
    }

    public Judgment judgeAndSave(MemberContext context, Policy policy, List<EligibilityRule> rules, LocalDateTime now) {
        Judgment judgment = engine.judge(policy, rules, context.profile(),
                context.duplicateRestrictedPolicyIds().contains(policy.getId()), now);
        matchRepository.save(PolicyMatch.of(context.memberId(), policy.getId(), judgment.status(),
                jsonMapper.writeValueAsString(judgment.reasons()), judgment.missingFields(), judgment.ruleVersion(),
                judgment.ruleRecheck(), now));
        return judgment;
    }

    public record MemberContext(Long memberId, MemberProfile profile, Set<Long> duplicateRestrictedPolicyIds) {
    }
}
