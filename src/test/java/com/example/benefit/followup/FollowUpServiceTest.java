package com.example.benefit.followup;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.followup.dto.FollowUpAnswerResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.FollowUpQuestion;
import com.example.benefit.onboarding.OnboardingStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 보완 질문·재판정 (API-020/021, ONB-04). */
@SpringBootTest
@Transactional
class FollowUpServiceTest {

    private static final long MEMBER = 81L;

    @Autowired FollowUpService followUpService;
    @Autowired PolicyMatchRepository matchRepository;
    @Autowired MemberFollowUpAnswerRepository answerRepository;
    @Autowired EligibilityJobRepository jobRepository;
    @Autowired OnboardingStore onboardingStore;
    @Autowired Clock clock;

    @Test
    void list_builds_questions_from_needs_info_missing_fields() {
        saveMatch(100L, MatchStatus.NEEDS_INFO, List.of("householdSize", "householdMonthlyIncome"));
        saveMatch(101L, MatchStatus.NEEDS_INFO, List.of("householdSize")); // 중복 필드 → 한 번만

        List<FollowUpQuestion> questions = followUpService.list(MEMBER).questions();

        assertThat(questions).extracting(FollowUpQuestion::questionId)
                .containsExactlyInAnyOrder("flup_householdSize", "flup_householdMonthlyIncome");
        FollowUpQuestion household = questions.stream()
                .filter(q -> q.questionId().equals("flup_householdSize")).findFirst().orElseThrow();
        assertThat(household.conditionName()).isEqualTo("가구원 수");
        assertThat(household.policyId()).isNotNull();
    }

    @Test
    void list_ignores_non_needs_info_and_matches_without_missing_fields() {
        saveMatch(110L, MatchStatus.LIKELY, List.of("householdSize"));   // NEEDS_INFO 아님
        saveMatch(111L, MatchStatus.NEEDS_INFO, List.of());              // 빠진 필드 없음

        assertThat(followUpService.list(MEMBER).questions()).isEmpty();
    }

    @Test
    void list_excludes_fields_answered_within_30_days_but_not_older() {
        saveMatch(120L, MatchStatus.NEEDS_INFO, List.of("householdSize", "kosafBracket"));
        LocalDateTime now = LocalDateTime.now(clock);
        answerRepository.save(MemberFollowUpAnswer.of(MEMBER, "householdSize", FollowUpResolution.UNKNOWN, now.minusDays(10)));
        answerRepository.save(MemberFollowUpAnswer.of(MEMBER, "kosafBracket", FollowUpResolution.ANSWERED, now.minusDays(31)));

        List<FollowUpQuestion> questions = followUpService.list(MEMBER).questions();

        // 10일 전 '모름'으로 답한 가구원 수는 제외, 31일 전 답한 학자금 구간은 다시 나온다.
        assertThat(questions).extracting(FollowUpQuestion::questionId).containsExactly("flup_kosafBracket");
    }

    @Test
    void answer_records_resolution_writes_profile_and_triggers_rejudgment() {
        FollowUpAnswerResponse response = followUpService.answer(MEMBER, "flup_householdSize",
                new FollowUpAnswerRequest(3));

        assertThat(response.questionId()).isEqualTo("flup_householdSize");
        assertThat(response.jobId()).isNotBlank();
        assertThat(answerRepository.findByMemberIdAndField(MEMBER, "householdSize")).get()
                .extracting(MemberFollowUpAnswer::getResolution).isEqualTo(FollowUpResolution.ANSWERED);
        assertThat(onboardingStore.allAnswers(MEMBER).get(OnboardingStep.OTHER)).containsEntry("householdSize", 3);
        assertThat(jobRepository.findActive(MEMBER)).isPresent();
    }

    @Test
    void answer_unknown_is_recorded_but_not_written_to_profile() {
        followUpService.answer(MEMBER, "flup_householdSize", new FollowUpAnswerRequest("UNKNOWN"));

        assertThat(answerRepository.findByMemberIdAndField(MEMBER, "householdSize")).get()
                .extracting(MemberFollowUpAnswer::getResolution).isEqualTo(FollowUpResolution.UNKNOWN);
        assertThat(onboardingStore.allAnswers(MEMBER)).doesNotContainKey(OnboardingStep.OTHER);
    }

    @Test
    void consecutive_answers_share_one_rejudgment_job() {
        FollowUpAnswerResponse first = followUpService.answer(MEMBER, "flup_householdSize", new FollowUpAnswerRequest(3));
        FollowUpAnswerResponse second = followUpService.answer(MEMBER, "flup_kosafBracket", new FollowUpAnswerRequest("GA"));

        assertThat(second.jobId()).isEqualTo(first.jobId());
        assertThat(jobRepository.findActive(MEMBER)).get().extracting(j -> j.getJobId()).isEqualTo(first.jobId());
    }

    private void saveMatch(long policyId, MatchStatus status, List<String> missingFields) {
        matchRepository.save(PolicyMatch.of(MEMBER, policyId, status, null, missingFields, 1, false,
                LocalDateTime.now(clock)));
    }
}
