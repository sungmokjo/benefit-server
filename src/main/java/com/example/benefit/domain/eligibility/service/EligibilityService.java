package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.eligibility.dto.PolicyEligibilityResponse;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/** 정책별 조건 판정·근거(API-029). 조회할 때 지금 프로필로 다시 판정하고 결과를 남긴다. */
@Service
@RequiredArgsConstructor
public class EligibilityService {

    /** 상세 조회 때 다시 판정해 상태가 바뀌면 변경 이력에 남기는 계기. */
    static final String POLICY_VIEW = "POLICY_VIEW";

    private final PolicyRepository policyRepository;
    private final EligibilityRuleRepository ruleRepository;
    private final EligibilityQueryRepository queryRepository;
    private final MemberPolicyJudge judge;
    private final Clock clock;

    @Transactional
    public PolicyEligibilityResponse policyEligibility(Long memberId, Long policyId) {
        Policy policy = policyRepository.getById(policyId);
        LocalDateTime now = LocalDateTime.now(clock);
        Judgment judgment = judge.judgeAndSave(judge.context(memberId), policy, ruleRepository.findApproved(policyId), now,
                POLICY_VIEW);
        return new PolicyEligibilityResponse(policyId, judgment.status(), judgment.judged() ? judgment.status().label() : null,
                judgment.reasons(),
                judgment.missingFields(), judgment.ruleVersion(), judgment.ruleRecheck(), KoreanTime.toOffset(now),
                queryRepository.findPolicyUpdatedAt(policyId).orElse(null), PolicyEligibilityResponse.DISCLAIMER);
    }
}
