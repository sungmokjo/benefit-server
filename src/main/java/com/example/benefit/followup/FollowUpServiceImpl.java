package com.example.benefit.followup;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.service.EligibilityJobService;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.followup.dto.FollowUpAnswerResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse;
import com.example.benefit.onboarding.AnswerChecker;
import com.example.benefit.onboarding.OnboardingStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * 판정 보완 질문 서비스 (ONB-04).
 * 판정이 UNKNOWN으로 남긴 빠진 필드({@code user_policy_match.missing_fields})에서 질문을 만들고,
 * 답변을 기록·프로필 반영 후 재판정을 건다. 재판정은 이미 진행 중인 작업이 있으면 합쳐진다.
 */
@Service
public class FollowUpServiceImpl implements FollowUpService {

    private static final String TRIGGER_REASON = "FOLLOW_UP_ANSWER";

    private final PolicyMatchRepository matchRepository;
    private final MemberFollowUpAnswerRepository answerRepository;
    private final OnboardingStore onboardingStore;
    private final EligibilityJobService jobService;
    private final FollowUpQuestionCatalog catalog;
    private final AskableFields askableFields;
    private final AnswerChecker answerChecker;
    private final ConsentService consentService;
    private final MemberRepository memberRepository;
    private final Clock clock;

    public FollowUpServiceImpl(PolicyMatchRepository matchRepository, MemberFollowUpAnswerRepository answerRepository,
                               OnboardingStore onboardingStore, EligibilityJobService jobService,
                               FollowUpQuestionCatalog catalog, AskableFields askableFields, AnswerChecker answerChecker,
                               ConsentService consentService, MemberRepository memberRepository, Clock clock) {
        this.matchRepository = matchRepository;
        this.answerRepository = answerRepository;
        this.onboardingStore = onboardingStore;
        this.jobService = jobService;
        this.catalog = catalog;
        this.askableFields = askableFields;
        this.answerChecker = answerChecker;
        this.consentService = consentService;
        this.memberRepository = memberRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public FollowUpQuestionsResponse list(Long memberId) {
        // 민감정보(장애·보훈 등)는 동의가 있어야 묻는다. 동의가 없으면 답 대신 동의 안내를 받도록 플래그를 세운다.
        boolean needsSensitiveConsent = !consentService.hasAgreed(memberId, ConsentType.SENSITIVE);
        OffsetDateTime askedAt = KstTime.now();
        return new FollowUpQuestionsResponse(openFields(memberId).stream()
                .map(open -> catalog.question(open.field(), open.policyId(), askedAt, needsSensitiveConsent))
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public int count(Long memberId) {
        return (int) openFields(memberId).stream().map(OpenField::field).distinct().count();
    }

    @Override
    @Transactional
    public FollowUpAnswerResponse answer(Long memberId, String questionId, FollowUpAnswerRequest request) {
        memberRepository.lock(memberId);
        String field = catalog.fieldOf(questionId);
        if (!catalog.has(field)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "없는 질문이에요");
        }
        FollowUpResolution resolution = resolve(request.value());
        if (resolution == FollowUpResolution.ANSWERED) {
            answerChecker.checkAnswer("value", catalog.stepOf(field), catalog.storageKeyOf(field), request.value());
        }

        // 민감정보는 처리 동의 없이 저장하지 않는다(동의 먼저). '모름'·'응답 안 함'에는 민감정보가 없어 그대로 받는다.
        if (resolution == FollowUpResolution.ANSWERED && catalog.isSensitive(field)
                && !consentService.hasAgreed(memberId, ConsentType.SENSITIVE)) {
            throw new ApiException(ErrorCode.SENSITIVE_CONSENT_REQUIRED);
        }

        LocalDateTime now = LocalDateTime.now(clock);

        answerRepository.findByMemberIdAndField(memberId, field).ifPresentOrElse(
                existing -> existing.record(resolution, now),
                () -> answerRepository.save(MemberFollowUpAnswer.of(memberId, field, resolution, now)));

        if (resolution == FollowUpResolution.ANSWERED) {
            writeToProfile(memberId, field, request.value());
        } else if (catalog.isSensitive(field) && onboardingStore.removeAnswer(memberId, field)) {
            // 전에 저장한 답이 있으면 이번에 고른 '모름'·'응답 안 함'으로 바꾼다. 그대로 두면 다음 판정이 전에 한 답을 쓴다.
            onboardingStore.putAnswer(memberId, catalog.stepOf(field), field, resolution.name());
        }

        String jobId = jobService.start(memberId, TRIGGER_REASON).getJobId();
        return new FollowUpAnswerResponse(questionId, jobId);
    }

    /**
     * 지금 답할 수 있는 항목과 그 답이 필요한 정책. 질문 목록과 질문 수가 어긋나지 않게 둘 다 여기서 만든다.
     * 같은 항목이라도 그 답이 필요한 정책마다 넣는다(판정 상태 NEEDS_INFO만). 화면은 정책 카드에서 열면 그 정책의 질문만
     * 고르고, 전체를 열면 questionId가 같은 질문을 한 번만 보여준다.
     */
    private List<OpenField> openFields(Long memberId) {
        // 판정도 같은 기준으로 묻지만, 답한 뒤 재판정이 끝날 때까지는 방금 답한 항목이 판정에 남아 있어 여기서도 거른다.
        // 카탈로그에 없는 필드도 제대로 물을 수 없어(자유 입력이 판정을 깨뜨림) 여기서 빠진다.
        Set<String> askable = askableFields.of(memberId);
        return matchRepository.findMissingFields(memberId).stream()
                .flatMap(match -> Arrays.stream(match.missingFields().split(","))
                        .filter(askable::contains)
                        .map(field -> new OpenField(field, match.policyId())))
                .toList();
    }

    private record OpenField(String field, Long policyId) {
    }

    /**
     * 보완 답변을 그 필드의 원래 단계·키에 저장한다. 다른 단계에 남은 같은 값(거주 지역은 regionCode·sigunguCode
     * 둘 다)을 먼저 지워, 나중에 내 정보에서 고친 값이 보완 답변에 가려지지 않게 한다.
     */
    private void writeToProfile(Long memberId, String field, Object value) {
        String storageKey = catalog.storageKeyOf(field);
        onboardingStore.removeAnswer(memberId, field);
        if (!storageKey.equals(field)) {
            onboardingStore.removeAnswer(memberId, storageKey);
        }
        onboardingStore.putAnswer(memberId, catalog.stepOf(field), storageKey, value);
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
}
