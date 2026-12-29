package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.domain.consent.dto.ConsentUpdateResponse.ReJudgment;
import com.example.benefit.domain.consent.service.ReJudgmentRequester;
import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityChangeRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.privacy.ProcessingSuspension;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 한 명의 전체 정책 판정 작업을 만들고 나눠 준다(ELG-01 트리거: 상황 입력 완료, 프로필·동의 변경, 신청·수령 정책 변경, 매일 갱신).
 * 아직 시작하지 않은 작업이 있으면 새로 만들지 않고 합친다. 이미 판정 중이면 그 뒤에 바뀐 입력을 놓치지 않게 하나를 더
 * 줄 세우고, 한 회원의 작업은 한 번에 하나만 돌린다(먼저 시작한 판정이 나중 결과를 덮어쓰지 않게).
 */
@Service
@RequiredArgsConstructor
public class EligibilityJobService implements ReJudgmentRequester {

    private static final DateTimeFormatter JOB_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    static final String TRACKED_POLICY_CHANGED = "TRACKED_POLICY_CHANGED";

    private final EligibilityJobRepository jobRepository;
    private final EligibilityChangeRepository changeRepository;
    private final EligibilityQueryRepository queryRepository;
    private final PolicyMatchRepository matchRepository;
    private final OnboardingStore onboardingStore;
    private final ProcessingSuspension processingSuspension;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public EligibilityJob start(Long memberId, String triggerReason) {
        LocalDateTime now = LocalDateTime.now(clock);
        // 합치면 작업 행이 이 트랜잭션이 끝날 때까지 잠겨서, 지금 바꾼 입력이 커밋된 뒤에 판정이 시작된다
        EligibilityJob job = jobRepository.findQueued(memberId)
                .filter(queued -> jobRepository.joinQueued(queued.getJobId(), triggerReason, now))
                .orElseGet(() -> jobRepository.save(EligibilityJob.queued(newJobId(now), memberId, triggerReason, now)));
        eventPublisher.publishEvent(new EligibilityJobRequestedEvent(job.getJobId()));
        return job;
    }

    /** 받고 있거나 신청한 정책이 늘거나 줄었을 때: 다른 정책과의 중복 수혜 판정이 달라진다. */
    @Transactional
    public void trackedPoliciesChanged(Long memberId) {
        start(memberId, TRACKED_POLICY_CHANGED);
    }

    /**
     * 이름만 적은 받은 지원을 지웠을 때. 회원이 직접 적은 말이라 변경 이력의 이유 문장에도 남기지 않는다.
     * 지우기 전의 이름으로 돌고 있는 판정은 {@link #request}처럼 멈춘다.
     */
    @Transactional
    public void receivedNameRemoved(Long memberId, String name) {
        changeRepository.clearDuplicateReasons(memberId, EligibilityEngine.duplicateWith(name));
        stopRunning(memberId);
        start(memberId, TRACKED_POLICY_CHANGED);
    }

    /** 첫 판정은 변경 이력을 남기지 않아 멈추지 않는다. */
    private void stopRunning(Long memberId) {
        if (matchRepository.existsByMemberId(memberId)) {
            jobRepository.deleteRunning(memberId);
        }
    }

    private static String newJobId(LocalDateTime now) {
        return "jdg_" + now.format(JOB_DATE) + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    /**
     * 민감정보 동의 철회·정보 항목 삭제로 다시 판정한다. 변경 이력의 이유 문장에는 방금 지운 값이 들어 있을 수 있어
     * 문장만 바로 지운다(어떤 정책이 어떻게 바뀌었는지는 남는다). 처리 정지 중이면 판정하지 않고 empty.
     *
     * <p>지우기 전의 답으로 돌고 있는 판정은 작업을 지워 멈춘다: 그대로 두면 지운 값이 든 문장을 뒤늦게 다시 남긴다.
     * 첫 판정은 변경 이력을 남기지 않고 결과는 이번 판정이 덮어쓰므로 멈추지 않는다(모든 결과를 한 번에 커밋해 오래 기다리게 된다).
     * 판정과 같은 순서(이력 → 작업)로 잠가 서로 기다리지 않게 한다.
     */
    @Override
    @Transactional
    public Optional<ReJudgment> request(Long memberId, String reason) {
        changeRepository.clearReasons(memberId);
        stopRunning(memberId);
        if (processingSuspension.isActive(memberId)) {
            return Optional.empty();
        }
        EligibilityJob job = start(memberId, reason);
        return Optional.of(new ReJudgment(job.getJobId(), job.getStatus().name()));
    }

    /**
     * 이 회원의 다음 작업을 실행 중으로 바꿔 가져간다. 다른 판정이 돌고 있으면 가져가지 않는다
     * (그 판정이 끝나면서 이어서 가져간다). 함께 기다리던 작업은 이번 판정에 합쳐 지운다.
     * 상황 입력을 마친 회원만 판정한다: 탈퇴하면 입력이 지워지므로, 탈퇴와 겹쳐 뒤늦게 생긴 작업도 여기서 버린다.
     * 개인정보 처리 정지 중인 회원(PRF-02)의 작업도 어디서 요청했든 여기서 버린다.
     */
    @Transactional
    public Optional<EligibilityJob> claim(Long memberId) {
        List<EligibilityJob> active = jobRepository.lockActive(memberId);
        if (active.isEmpty() || active.stream().anyMatch(job -> job.getStatus() == JobStatus.RUNNING)) {
            return Optional.empty();
        }
        if (onboardingStore.header(memberId).status() != OnboardingStatus.COMPLETED || processingSuspension.isActive(memberId)) {
            active.forEach(jobRepository::delete);
            return Optional.empty();
        }
        EligibilityJob job = active.getLast();
        active.stream().filter(other -> other != job).forEach(jobRepository::delete);
        job.run(queryRepository.findInputChangedAt(memberId).orElse(null));
        return Optional.of(job);
    }

    /** 서버가 꺼지면서 끊긴 작업을 처음부터 다시 돌린다(서버 한 대 기준). */
    @Transactional
    public void resumeInterrupted() {
        jobRepository.requeueRunning();
        jobRepository.findAllQueued().forEach(job -> eventPublisher.publishEvent(new EligibilityJobRequestedEvent(job.getJobId())));
    }
}
