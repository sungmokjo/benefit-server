package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.eligibility.dto.PolicyEligibilityResponse;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.privacy.ProcessingSuspension;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** 정책별 조건 판정·근거(API-029). 조회할 때 지금 프로필로 다시 판정하고, 판정해 둔 결과가 있으면 바꾼다. */
@Service
@RequiredArgsConstructor
public class EligibilityService {

    /** 상세 조회 때 다시 판정해 상태가 바뀌면 변경 이력에 남기는 계기. */
    static final String POLICY_VIEW = "POLICY_VIEW";

    private final PolicyRepository policyRepository;
    private final EligibilityQueryRepository queryRepository;
    private final MemberPolicyJudge judge;
    private final ProcessingSuspension processingSuspension;
    private final Clock clock;

    @Transactional
    public PolicyEligibilityResponse policyEligibility(Long memberId, Long policyId) {
        Policy policy = policyRepository.getById(policyId);
        LocalDateTime now = LocalDateTime.now(clock);
        if (processingSuspension.isActive(memberId)) {
            // 처리 정지 중이면 회원 정보를 읽지 않는다. '추가 정보 필요'로 주면 이미 입력한 것을 다시 묻게 된다
            return new PolicyEligibilityResponse(policyId, MatchStatus.NOT_JUDGED, MatchStatus.NOT_JUDGED.label(), List.of(),
                    List.of(), null, false, KoreanTime.toOffset(now), queryRepository.findPolicyUpdatedAt(policyId).orElse(null),
                    PolicyEligibilityResponse.DISCLAIMER);
        }
        Judgment judgment = judge.judgeAndRefresh(judge.context(memberId), policy, now, POLICY_VIEW);
        return new PolicyEligibilityResponse(policyId, judgment.status(), judgment.status().label(), judgment.reasons(),
                judgment.missingFields(), judgment.ruleVersion(), judgment.ruleRecheck(), KoreanTime.toOffset(now),
                queryRepository.findPolicyUpdatedAt(policyId).orElse(null), PolicyEligibilityResponse.DISCLAIMER);
    }
}
