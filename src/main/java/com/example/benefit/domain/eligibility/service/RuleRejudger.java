package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 규칙이 바뀐 정책만 다시 판정한다(ADM-01). 이미 있는 판정 결과만 고친다: 첫 결과는 판정 작업이 한꺼번에 남겨야 하고,
 * 그사이 탈퇴한 회원의 결과를 되살리지 않기 위해서다. 중간에 서버가 꺼져 못 한 회원은 매일 도는 재판정이 맞춘다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RuleRejudger {

    static final String RULES_UPDATED = "RULES_UPDATED";

    private final MemberPolicyJudge judge;
    private final EligibilityRuleRepository ruleRepository;
    private final PolicyMatchRepository matchRepository;
    private final PolicyRepository policyRepository;
    private final Clock clock;

    /** 회원이 많으면 오래 걸리므로 서버 시작과 수집을 붙잡지 않게 따로 돌린다. */
    @Async
    void rejudgeAsync(Set<Long> policyIds) {
        rejudge(policyIds);
    }

    /** 정책 묶음마다 모든 회원을 판정한다: 정책과 규칙을 한 번만 읽고, 도는 동안 바뀐 회원 정보도 묶음마다 다시 읽는다. */
    void rejudge(Set<Long> policyIds) {
        List<Long> memberIds = matchRepository.findMemberIds();
        LocalDateTime now = LocalDateTime.now(clock);
        Set<Long> failed = new HashSet<>();
        for (List<Long> chunk : RuleSyncService.chunks(policyIds)) {
            List<Policy> policies = policyRepository.findByIdIn(chunk);
            Map<Long, List<EligibilityRule>> rules = ruleRepository.findApproved(chunk);
            for (Long memberId : memberIds) {
                try {
                    judge.refresh(judge.context(memberId), policies, rules, now, RULES_UPDATED);
                } catch (RuntimeException e) {
                    if (failed.add(memberId)) {
                        log.warn("Re-judging member {} after a rule change skipped", memberId, e);
                    }
                }
            }
        }
        log.info("Re-judged {} policies for {} members after a rule change ({} skipped)", policyIds.size(), memberIds.size(),
                failed.size());
    }
}
