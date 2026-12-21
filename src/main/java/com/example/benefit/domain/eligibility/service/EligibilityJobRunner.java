package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge.MemberContext;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 판정 작업 실행: 모든 정책을 판정해 결과를 남기고 진행률을 갱신한다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class EligibilityJobRunner {

    static final int PROGRESS_INTERVAL = 20;

    private final EligibilityJobRepository jobRepository;
    private final PolicyRepository policyRepository;
    private final EligibilityRuleRepository ruleRepository;
    private final MemberPolicyJudge judge;
    private final Clock clock;

    public void run(String jobId) {
        Optional<EligibilityJob> job = jobRepository.findById(jobId);
        if (job.isEmpty() || job.get().getStatus() != JobStatus.QUEUED) {
            return;
        }
        List<Policy> policies = policyRepository.findAll();
        if (!jobRepository.markRunning(jobId, policies.size())) {
            return;
        }
        int processed = 0;
        try {
            Map<Long, List<EligibilityRule>> rules = ruleRepository.findAllApproved();
            MemberContext context = judge.context(job.get().getMemberId());
            LocalDateTime judgedAt = LocalDateTime.now(clock);
            for (Policy policy : policies) {
                judge.judgeAndSave(context, policy, rules.getOrDefault(policy.getId(), List.of()), judgedAt,
                        job.get().getTriggerReason());
                processed++;
                if (processed % PROGRESS_INTERVAL == 0) {
                    jobRepository.updateProgress(jobId, processed);
                }
            }
            jobRepository.finish(jobId, JobStatus.DONE, processed, LocalDateTime.now(clock));
        } catch (RuntimeException e) {
            log.error("Eligibility job {} failed after {} policies", jobId, processed, e);
            jobRepository.finish(jobId, JobStatus.FAILED, processed, LocalDateTime.now(clock));
        }
    }
}
