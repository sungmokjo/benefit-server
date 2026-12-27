package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge.MemberContext;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 판정 작업 실행: 모든 정책을 판정해 결과를 남기고 진행률을 갱신한다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class EligibilityJobRunner {

    /** 한 번에 읽고 저장할 정책 수. */
    static final int CHUNK_SIZE = 200;
    private static final int CLAIM_ATTEMPTS = 3;
    private static final String JOB_GONE = "Eligibility job {} stopped: the job is gone (member withdrawn, processing suspended or answers erased)";

    private final EligibilityJobService jobService;
    private final EligibilityJobRepository jobRepository;
    private final EligibilityQueryRepository queryRepository;
    private final PolicyMatchRepository matchRepository;
    private final MemberPolicyJudge judge;
    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /** 작업을 요청한 회원을 판정한다. 판정하는 동안 새로 줄 선 작업까지 이어서 한다. */
    public void run(String jobId) {
        Optional<Long> memberId = jobRepository.findById(jobId).map(EligibilityJob::getMemberId);
        if (memberId.isEmpty()) {
            return;
        }
        Optional<EligibilityJob> job = claim(memberId.get());
        while (job.isPresent()) {
            judgeAll(job.get());
            job = claim(memberId.get());
        }
    }

    /**
     * 다음 작업을 가져온다. 같은 회원의 새 요청이 작업을 만드는 순간과 겹치면 서로 기다리다(교착) DB가 이쪽을 되돌릴 수 있다.
     * 그대로 끝내면 작업이 대기에 남을 수 있어 다시 가져온다.
     */
    private Optional<EligibilityJob> claim(Long memberId) {
        for (int attempt = 1; ; attempt++) {
            try {
                return jobService.claim(memberId);
            } catch (PessimisticLockingFailureException e) {
                if (attempt == CLAIM_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    private void judgeAll(EligibilityJob job) {
        JobStatus result = JobStatus.FAILED;
        int processed = 0;
        try {
            List<Long> policyIds = queryRepository.findPolicyIds();
            int total = policyIds.size();
            MemberContext context = judge.context(job.getMemberId());
            LocalDateTime judgedAt = LocalDateTime.now(clock);
            // 첫 판정은 한 번에 커밋한다. 일부만 보이는 동안 '새 맞춤 정책' 알림이 돌면 나머지를 새로 생긴 정책으로 보내기 때문이다
            int commitSize = matchRepository.existsByMemberId(job.getMemberId()) ? CHUNK_SIZE : total;
            while (processed < total) {
                int next = Math.min(processed + commitSize, total);
                if (!judgeAndCommit(job, context, policyIds.subList(processed, next), judgedAt, next, total)) {
                    log.info(JOB_GONE, job.getJobId());
                    return;
                }
                processed = next;
            }
            result = JobStatus.DONE;
        } catch (RuntimeException e) {
            // 저장하려던 결과가 먼저 지워져 난 오류다. 되돌려져 남은 결과가 없고, 고칠 것도 없다
            if (isGone(job.getJobId())) {
                log.info(JOB_GONE, job.getJobId());
                return;
            }
            log.error("Eligibility job {} failed after {} policies", job.getJobId(), processed, e);
        } finally {
            jobRepository.finish(job.getJobId(), result, processed, LocalDateTime.now(clock));
        }
    }

    /** 작업이 지워졌는지. DB가 끊기는 등으로 확인할 수 없으면 처음 난 오류가 로그에 남게 false. */
    private boolean isGone(String jobId) {
        try {
            return jobRepository.findById(jobId).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * 정책들을 판정해 진행률과 함께 한 트랜잭션으로 저장한다. 판정하는 동안 탈퇴하거나 처리가 정지돼(PRF-02)
     * 작업 행이 지워졌으면 저장을 되돌리고 false(지운 결과를 다시 남기지 않는다).
     */
    private boolean judgeAndCommit(EligibilityJob job, MemberContext context, List<Long> policyIds, LocalDateTime judgedAt,
                                   int processed, int total) {
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            for (int from = 0; from < policyIds.size(); from += CHUNK_SIZE) {
                judge.judgeAndSave(context, policyIds.subList(from, Math.min(from + CHUNK_SIZE, policyIds.size())), judgedAt,
                        job.getTriggerReason());
                // 묶음마다 비워, 정책이 많아도 한 묶음만큼만 메모리에 둔다
                entityManager.flush();
                entityManager.clear();
            }
            // 결과를 쓴 다음 작업 행을 바꾼다: 탈퇴 정리와 같은 순서로 잠가 서로 기다리지 않게 한다
            boolean alive = jobRepository.updateProgress(job.getJobId(), processed, total);
            if (!alive) {
                status.setRollbackOnly();
            }
            return alive;
        }));
    }
}
