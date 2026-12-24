package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse.Job;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse.StaleSource;
import com.example.benefit.domain.eligibility.dto.PolicyEligibilityResponse;
import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.followup.FollowUpService;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.FollowUpQuestion;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.privacy.ProcessingSuspension;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 판정 요약·진행 상태(API-028). 상황 입력을 마친 회원이 아직 판정받지 않았거나, 판정한 뒤로 입력이 바뀌었거나,
 * 지난 판정이 실패했으면 판정 작업을 시작한다.
 */
@Service
@RequiredArgsConstructor
public class EligibilitySummaryService {

    static final String FIRST_JUDGMENT = "FIRST_SUMMARY_VIEW";
    static final String INPUT_CHANGED = "PROFILE_UPDATED";
    static final String RETRY = "RETRY_AFTER_FAILURE";
    /** 실패한 뒤 이만큼 지나 다시 조회하면 새로 판정한다(방금 실패한 것은 화면이 실패 안내를 보여준다). */
    static final Duration RETRY_AFTER = Duration.ofSeconds(10);
    /** 대기한 지 이만큼 지나도 시작하지 않았으면 다시 요청한다(DB 오류 등으로 시작하지 못한 작업이 '판정 중'에 멈추지 않게). */
    static final Duration REQUEST_AGAIN_AFTER = Duration.ofMinutes(1);
    static final int DEADLINE_SOON_DAYS = 7;
    /**
     * 요약에 세는 상태, 화면 표시 순서. 분류 결과 화면이 모두 더해 "정책 N개를 확인했어요"로 보여주므로
     * 조건을 맞춰 본 정책은 대상 아님까지 모두 넣고, 검수된 조건이 없어 맞춰 보지 못한 정책(NOT_JUDGED)은 뺀다.
     */
    static final List<MatchStatus> COUNTED = List.of(MatchStatus.LIKELY, MatchStatus.DUPLICATE_CHECK, MatchStatus.NEEDS_INFO,
            MatchStatus.NOTICE_CHECK, MatchStatus.PARTIAL, MatchStatus.UPCOMING, MatchStatus.CLOSED, MatchStatus.NOT_ELIGIBLE);
    /** 마감 임박으로 세는 상태(이미 끝났거나 대상이 아닌 정책은 뺀다). */
    private static final List<MatchStatus> DEADLINE_COUNTED = COUNTED.stream()
            .filter(status -> status != MatchStatus.CLOSED && status != MatchStatus.NOT_ELIGIBLE)
            .toList();

    private final OnboardingStore onboardingStore;
    private final ProcessingSuspension processingSuspension;
    private final EligibilityJobRepository jobRepository;
    private final EligibilityJobService jobService;
    private final PolicyMatchRepository matchRepository;
    private final EligibilityQueryRepository queryRepository;
    private final FollowUpService followUpService;
    private final ConsentService consentService;
    private final Clock clock;

    /** 조회가 겹쳐 기다린 뒤에는 먼저 온 조회가 방금 만든 작업이 보여야 해서 READ_COMMITTED로 읽는다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EligibilitySummaryResponse summary(Long memberId) {
        Map<MatchStatus, Integer> counts = new LinkedHashMap<>();
        COUNTED.forEach(status -> counts.put(status, 0));
        List<StaleSource> staleSources = queryRepository.findStaleSources().stream()
                .map(source -> new StaleSource(source.source(), KoreanTime.toOffset(source.lastSuccessAt())))
                .toList();
        // 상황 입력을 마치기 전과 개인정보 처리 정지 중에는 판정하지 않는다(화면: '아직 판정한 결과가 없어요')
        boolean suspended = processingSuspension.isActive(memberId);
        if (suspended || onboardingStore.header(memberId).status() != OnboardingStatus.COMPLETED) {
            return new EligibilitySummaryResponse(null, counts, 0, 0, null, staleSources, PolicyEligibilityResponse.DISCLAIMER,
                    suspended);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime today = now.toLocalDate().atStartOfDay();
        EligibilityJob job = currentJob(memberId, now);
        matchRepository.countByStatus(memberId).forEach(row -> counts.computeIfPresent(row.status(), (status, zero) -> (int) row.count()));
        return new EligibilitySummaryResponse(Job.of(job), counts,
                (int) matchRepository.countEndingBefore(memberId, DEADLINE_COUNTED, now, today,
                        today.plusDays(DEADLINE_SOON_DAYS + 1)),
                followUpQuestions(memberId),
                jobRepository.findLastFinishedAt(memberId).map(KoreanTime::toOffset).orElse(null),
                staleSources, PolicyEligibilityResponse.DISCLAIMER, false);
    }

    /** 최근 작업. 새로 판정해야 하면 시작한다. */
    private EligibilityJob currentJob(Long memberId, LocalDateTime now) {
        Optional<EligibilityJob> latest = jobRepository.findLatest(memberId);
        if (reasonToStart(memberId, latest, now).isPresent()) {
            // 같은 회원의 조회가 겹쳐도 작업은 하나만 만든다: 동의 행을 잠가 한 조회씩 들어와, 그 사이 만든 작업이 있는지 다시 본다
            consentService.lockAgreed(memberId, ConsentType.PRIVACY_REQUIRED);
            latest = jobRepository.findLatest(memberId);
            Optional<String> reason = reasonToStart(memberId, latest, now);
            if (reason.isPresent()) {
                return jobService.start(memberId, reason.get());
            }
        }
        return latest.orElseThrow();
    }

    /** 새로 판정해야 하는 이유. 최근 작업을 그대로 보여주면 되면 empty. */
    private Optional<String> reasonToStart(Long memberId, Optional<EligibilityJob> latest, LocalDateTime now) {
        if (latest.isEmpty()) {
            return Optional.of(FIRST_JUDGMENT);
        }
        EligibilityJob job = latest.get();
        if (job.isOutdated(queryRepository.findInputChangedAt(memberId).orElse(null))) {
            return Optional.of(INPUT_CHANGED);
        }
        if (job.getStatus() == JobStatus.FAILED && job.getFinishedAt().isBefore(now.minus(RETRY_AFTER))) {
            return Optional.of(RETRY);
        }
        if (job.getStatus() == JobStatus.QUEUED && job.getRequestedAt().isBefore(now.minus(REQUEST_AGAIN_AFTER))) {
            return Optional.of(job.getTriggerReason());
        }
        return Optional.empty();
    }

    /**
     * 지금 답할 수 있는 보완 질문 수. 화면이 "보완 질문 N개에 답하기"로 보여준 뒤 질문 목록(API-020)을 열므로 그 목록에서 센다.
     * 한 질문이 여러 정책에 붙어 올 수 있어 질문 ID로 센다.
     */
    private int followUpQuestions(Long memberId) {
        return (int) followUpService.list(memberId).questions().stream()
                .map(FollowUpQuestion::questionId)
                .distinct()
                .count();
    }
}
