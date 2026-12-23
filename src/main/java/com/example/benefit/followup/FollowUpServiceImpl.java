package com.example.benefit.followup;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.service.EligibilityJobService;
import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.followup.dto.FollowUpAnswerResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.FollowUpQuestion;
import com.example.benefit.onboarding.OnboardingStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 판정 보완 질문 서비스 (ONB-04).
 * 판정이 UNKNOWN으로 남긴 빠진 필드({@code user_policy_match.missing_fields})에서 질문을 만들고,
 * 답변을 기록·프로필 반영 후 재판정을 건다. 재판정은 이미 진행 중인 작업이 있으면 합쳐진다.
 */
@Service
public class FollowUpServiceImpl implements FollowUpService {

    private static final int RE_ASK_SUPPRESS_DAYS = 30;
    private static final String TRIGGER_REASON = "FOLLOW_UP_ANSWER";

    private final PolicyMatchRepository matchRepository;
    private final MemberFollowUpAnswerRepository answerRepository;
    private final OnboardingStore onboardingStore;
    private final EligibilityJobService jobService;
    private final FollowUpQuestionCatalog catalog;
    private final Clock clock;

    public FollowUpServiceImpl(PolicyMatchRepository matchRepository, MemberFollowUpAnswerRepository answerRepository,
                               OnboardingStore onboardingStore, EligibilityJobService jobService,
                               FollowUpQuestionCatalog catalog, Clock clock) {
        this.matchRepository = matchRepository;
        this.answerRepository = answerRepository;
        this.onboardingStore = onboardingStore;
        this.jobService = jobService;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public FollowUpQuestionsResponse list(Long memberId) {
        LocalDateTime recentSince = LocalDateTime.now(clock).minusDays(RE_ASK_SUPPRESS_DAYS);
        Set<String> recentlyAnswered = answerRepository.findByMemberId(memberId).stream()
                .filter(answer -> answer.getAnsweredAt().isAfter(recentSince))
                .map(MemberFollowUpAnswer::getField)
                .collect(Collectors.toSet());

        // 필드별 첫 매치의 policyId를 대표로 삼아 중복 없이 모은다(판정 상태 NEEDS_INFO만).
        Map<String, Long> fieldToPolicy = new LinkedHashMap<>();
        for (PolicyMatch match : matchRepository.findByMemberId(memberId)) {
            if (match.getStatus() != MatchStatus.NEEDS_INFO) {
                continue;
            }
            for (String field : missingFields(match.getMissingFields())) {
                if (!recentlyAnswered.contains(field)) {
                    fieldToPolicy.putIfAbsent(field, match.getPolicyId());
                }
            }
        }

        OffsetDateTime askedAt = KstTime.now();
        List<FollowUpQuestion> questions = fieldToPolicy.entrySet().stream()
                .map(entry -> catalog.question(entry.getKey(), entry.getValue(), askedAt))
                .toList();
        return new FollowUpQuestionsResponse(questions);
    }

    @Override
    @Transactional
    public FollowUpAnswerResponse answer(Long memberId, String questionId, FollowUpAnswerRequest request) {
        String field = catalog.fieldOf(questionId);
        FollowUpResolution resolution = resolve(request.value());
        LocalDateTime now = LocalDateTime.now(clock);

        answerRepository.findByMemberIdAndField(memberId, field).ifPresentOrElse(
                existing -> existing.record(resolution, now),
                () -> answerRepository.save(MemberFollowUpAnswer.of(memberId, field, resolution, now)));

        if (resolution == FollowUpResolution.ANSWERED) {
            onboardingStore.putAnswer(memberId, OnboardingStep.OTHER, field, request.value());
        }

        String jobId = jobService.start(memberId, TRIGGER_REASON).getJobId();
        return new FollowUpAnswerResponse(questionId, jobId);
    }

    /** '모름'·'응답 안 함' 마커만 그 처리로, 그 밖의 값은 실제 응답으로 본다. */
    private static FollowUpResolution resolve(Object value) {
        String marker = value instanceof String s ? s.strip() : null;
        if ("UNKNOWN".equals(marker)) {
            return FollowUpResolution.UNKNOWN;
        }
        if ("DECLINED".equals(marker)) {
            return FollowUpResolution.DECLINED;
        }
        return FollowUpResolution.ANSWERED;
    }

    private static List<String> missingFields(String joined) {
        if (joined == null || joined.isBlank()) {
            return List.of();
        }
        return List.of(joined.split(","));
    }
}
