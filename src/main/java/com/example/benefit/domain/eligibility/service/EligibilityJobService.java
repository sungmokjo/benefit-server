package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.consent.dto.ConsentUpdateResponse.ReJudgment;
import com.example.benefit.domain.consent.service.ReJudgmentRequester;
import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;

/**
 * 회원 한 명의 전체 정책 판정 작업을 만든다(ELG-01 트리거: 상황 입력 완료, 프로필·동의 변경, 매일 갱신).
 * 이미 대기·실행 중인 작업이 있으면 새로 만들지 않고 그 작업을 돌려준다.
 */
@Service
@RequiredArgsConstructor
public class EligibilityJobService implements ReJudgmentRequester {

    private static final DateTimeFormatter JOB_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final EligibilityJobRepository jobRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public EligibilityJob start(Long memberId, String triggerReason) {
        Optional<EligibilityJob> active = jobRepository.findActive(memberId);
        if (active.isPresent()) {
            return active.get();
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String jobId = "jdg_" + now.format(JOB_DATE) + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        EligibilityJob job = new EligibilityJob(jobId, memberId, JobStatus.QUEUED, triggerReason, 0, 0, now, null);
        jobRepository.insert(job);
        eventPublisher.publishEvent(new EligibilityJobRequestedEvent(jobId));
        return job;
    }

    /** 민감정보 동의 철회 등으로 다시 판정한다. */
    @Override
    @Transactional
    public Optional<ReJudgment> request(Long memberId, String reason) {
        EligibilityJob job = start(memberId, reason);
        return Optional.of(new ReJudgment(job.jobId(), job.status().name()));
    }
}
