package com.example.benefit.followup;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.followup.dto.FollowUpAnswerResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.FollowUpQuestion;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.Option;
import com.example.benefit.onboarding.OnboardingStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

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
    @Autowired ConsentRepository consentRepository;
    @Autowired Clock clock;

    @Test
    void list_builds_questions_from_needs_info_missing_fields() {
        saveMatch(100L, MatchStatus.NEEDS_INFO, List.of("householdSize", "householdMonthlyIncome"));
        saveMatch(101L, MatchStatus.NEEDS_INFO, List.of("householdSize"));

        List<FollowUpQuestion> questions = followUpService.list(MEMBER).questions();

        // 화면은 정책 카드에서 '정보 더 입력하기'를 누르면 그 정책의 질문만 보여준다. 한 정책에만 붙이면 나머지 정책에서는 빈 창이 열린다.
        assertThat(questions).extracting(FollowUpQuestion::policyId, FollowUpQuestion::questionId)
                .containsExactlyInAnyOrder(tuple(100L, "flup_householdSize"), tuple(100L, "flup_householdMonthlyIncome"),
                        tuple(101L, "flup_householdSize"));
        assertThat(questions).filteredOn(q -> q.questionId().equals("flup_householdSize"))
                .extracting(FollowUpQuestion::conditionName).containsOnly("가구원 수");
    }

    /** 판정 요약은 이 수를 "보완 질문 N개에 답하기"로 보여준 뒤 질문 목록을 연다. */
    @Test
    void 질문_수는_목록에_나오는_질문의_종류_수와_같다() {
        saveMatch(100L, MatchStatus.NEEDS_INFO, List.of("householdSize", "householdMonthlyIncome"));
        saveMatch(101L, MatchStatus.NEEDS_INFO, List.of("householdSize"));
        saveMatch(102L, MatchStatus.NEEDS_INFO, List.of("kosafBracket", "householdSize"));
        saveMatch(103L, MatchStatus.PARTIAL, List.of("maritalStatus"));       // NEEDS_INFO 아님
        saveMatch(104L, MatchStatus.NEEDS_INFO, List.of("mysteryField"));     // 질문이 없는 항목
        answerRepository.save(MemberFollowUpAnswer.of(MEMBER, "kosafBracket", FollowUpResolution.UNKNOWN, LocalDateTime.now(clock)));

        assertThat(followUpService.count(MEMBER)).isEqualTo(2);
        assertThat(followUpService.list(MEMBER).questions()).extracting(FollowUpQuestion::questionId)
                .containsOnly("flup_householdSize", "flup_householdMonthlyIncome");
        assertThat(followUpService.count(MEMBER + 1)).isZero();
    }

    /** 성별은 상황 입력에서 건너뛸 수 있다. 성별 조건만 남은 정책도 답할 질문이 있어야 한다. */
    @Test
    void 건너뛴_성별도_보완_질문으로_묻고_기본_정보에_저장한다() {
        saveMatch(105L, MatchStatus.NEEDS_INFO, List.of("gender"));

        assertThat(followUpService.list(MEMBER).questions()).singleElement().satisfies(question -> {
            assertThat(question.questionId()).isEqualTo("flup_gender");
            assertThat(question.options()).extracting(Option::value).containsExactly("MALE", "FEMALE");
        });
        followUpService.answer(MEMBER, "flup_gender", new FollowUpAnswerRequest("FEMALE"));

        assertThat(onboardingStore.allAnswers(MEMBER).get(OnboardingStep.BASIC)).containsEntry("gender", "FEMALE");
    }

    @Test
    void list_ignores_non_needs_info_and_matches_without_missing_fields() {
        saveMatch(110L, MatchStatus.LIKELY, List.of("householdSize"));   // NEEDS_INFO 아님
        saveMatch(111L, MatchStatus.NOTICE_CHECK, List.of());            // 공고를 봐야 알 수 있어 물을 것이 없음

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
        // 보완 답변은 그 필드의 원래 단계(가구원 수 → HOUSEHOLD)에 저장해, 나중에 내 정보에서 고친 값이 덮어쓸 수 있게 한다.
        assertThat(onboardingStore.allAnswers(MEMBER).get(OnboardingStep.HOUSEHOLD)).containsEntry("householdSize", 3);
        assertThat(jobRepository.findActive(MEMBER)).isPresent();
    }

    @Test
    void region_answer_is_stored_at_basic_region_code_not_sigungu() {
        // 이사 전: 보완 질문에 시·군·구로 답한 값이 OTHER 단계·sigunguCode로 남아 있었다면(옛 동작).
        onboardingStore.putAnswer(MEMBER, OnboardingStep.OTHER, "sigunguCode", "11680");

        followUpService.answer(MEMBER, "flup_sigunguCode", new FollowUpAnswerRequest("26110"));

        // 거주 지역은 BASIC/regionCode 한 곳으로만 저장되고, 옛 sigunguCode는 모든 단계에서 지워진다.
        assertThat(onboardingStore.allAnswers(MEMBER).get(OnboardingStep.BASIC)).containsEntry("regionCode", "26110");
        assertThat(onboardingStore.allAnswers(MEMBER).values()).noneMatch(step -> step.containsKey("sigunguCode"));
    }

    @Test
    void sensitive_question_is_flagged_and_blocked_without_consent() {
        saveMatch(130L, MatchStatus.NEEDS_INFO, List.of("disability"));

        // 동의 전: 질문은 나오되 '동의 먼저' 플래그가 서고, 답하려 하면 막힌다(저장 안 됨).
        FollowUpQuestion question = followUpService.list(MEMBER).questions().stream()
                .filter(q -> q.questionId().equals("flup_disability")).findFirst().orElseThrow();
        assertThat(question.requiresSensitiveConsent()).isTrue();
        assertThatThrownBy(() -> followUpService.answer(MEMBER, "flup_disability", new FollowUpAnswerRequest("true")))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(ErrorCode.SENSITIVE_CONSENT_REQUIRED);
    }

    @Test
    void sensitive_question_can_be_declined_without_consent() {
        // '모름'·'응답 안 함'에는 민감정보가 없으므로 동의 없이도 받는다. 프로필에는 아무것도 쓰지 않는다.
        followUpService.answer(MEMBER, "flup_disability", new FollowUpAnswerRequest("UNKNOWN"));
        followUpService.answer(MEMBER, "flup_veteran", new FollowUpAnswerRequest("DECLINED"));

        assertThat(answerRepository.findByMemberIdAndField(MEMBER, "disability")).get()
                .extracting(MemberFollowUpAnswer::getResolution).isEqualTo(FollowUpResolution.UNKNOWN);
        assertThat(answerRepository.findByMemberIdAndField(MEMBER, "veteran")).get()
                .extracting(MemberFollowUpAnswer::getResolution).isEqualTo(FollowUpResolution.DECLINED);
        assertThat(onboardingStore.allAnswers(MEMBER)).isEmpty();
    }

    /** 동의를 철회해도 예전 답은 남아 있다. '응답 안 함'을 골랐는데 그대로 두면 다시 동의했을 때 그 답이 되살아난다. */
    @Test
    void declining_a_sensitive_question_replaces_the_answer_saved_before_consent_was_withdrawn() {
        onboardingStore.saveStep(MEMBER, OnboardingStep.OTHER,
                Map.of("maritalStatus", "SINGLE", "disability", "true", "veteran", "true"));

        followUpService.answer(MEMBER, "flup_disability", new FollowUpAnswerRequest("DECLINED"));
        followUpService.answer(MEMBER, "flup_veteran", new FollowUpAnswerRequest("UNKNOWN"));

        assertThat(onboardingStore.allAnswers(MEMBER).get(OnboardingStep.OTHER)).containsOnly(
                Map.entry("maritalStatus", "SINGLE"), Map.entry("disability", "DECLINED"), Map.entry("veteran", "UNKNOWN"));
    }

    @Test
    void sensitive_question_is_answerable_after_consent() {
        saveMatch(131L, MatchStatus.NEEDS_INFO, List.of("disability"));
        consentRepository.append(MEMBER, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 1), true,
                LocalDateTime.now(clock));

        // 동의 후: 플래그가 사라지고 답이 프로필에 저장된다.
        assertThat(followUpService.list(MEMBER).questions().stream()
                .filter(q -> q.questionId().equals("flup_disability")).findFirst().orElseThrow()
                .requiresSensitiveConsent()).isNull();
        followUpService.answer(MEMBER, "flup_disability", new FollowUpAnswerRequest("true"));
        assertThat(onboardingStore.allAnswers(MEMBER).get(OnboardingStep.OTHER)).containsEntry("disability", "true");
    }

    /** 임신·출산 항목이 없던 동의 문구에 동의한 회원에게는 새 문구에 동의해야 묻는다. 전에 동의한 항목은 그대로 답할 수 있다. */
    @Test
    void sensitive_question_added_later_needs_consent_to_the_version_that_lists_it() {
        saveMatch(132L, MatchStatus.NEEDS_INFO, List.of("disability", "pregnancyStatus"));
        consentRepository.append(MEMBER, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 1), true, LocalDateTime.now(clock));

        assertThat(needsConsent("flup_disability")).isNull();
        assertThat(needsConsent("flup_pregnancyStatus")).isTrue();
        assertThatThrownBy(() -> followUpService.answer(MEMBER, "flup_pregnancyStatus", new FollowUpAnswerRequest("PREGNANT")))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(ErrorCode.SENSITIVE_CONSENT_REQUIRED);

        consentRepository.append(MEMBER, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 29), true, LocalDateTime.now(clock));
        assertThat(needsConsent("flup_pregnancyStatus")).isNull();
        followUpService.answer(MEMBER, "flup_pregnancyStatus", new FollowUpAnswerRequest("PREGNANT"));
        assertThat(onboardingStore.allAnswers(MEMBER).get(OnboardingStep.OTHER)).containsEntry("pregnancyStatus", "PREGNANT");
    }

    private Boolean needsConsent(String questionId) {
        return followUpService.list(MEMBER).questions().stream()
                .filter(q -> q.questionId().equals(questionId)).findFirst().orElseThrow().requiresSensitiveConsent();
    }

    @Test
    void list_excludes_fields_not_in_catalog() {
        saveMatch(140L, MatchStatus.NEEDS_INFO, List.of("householdSize", "mysteryField"));

        // 카탈로그에 정의된 필드만 질문이 된다 — 자유 입력이 판정을 깨뜨리는 미정의 필드는 뺀다.
        assertThat(followUpService.list(MEMBER).questions())
                .extracting(FollowUpQuestion::questionId).containsExactly("flup_householdSize");
    }

    @Test
    void answer_unknown_is_recorded_but_not_written_to_profile() {
        followUpService.answer(MEMBER, "flup_householdSize", new FollowUpAnswerRequest("UNKNOWN"));

        assertThat(answerRepository.findByMemberIdAndField(MEMBER, "householdSize")).get()
                .extracting(MemberFollowUpAnswer::getResolution).isEqualTo(FollowUpResolution.UNKNOWN);
        assertThat(onboardingStore.allAnswers(MEMBER)).doesNotContainKey(OnboardingStep.OTHER);
    }

    @Test
    void unknown_question_is_not_found() {
        assertThatThrownBy(() -> followUpService.answer(MEMBER, "flup_nope", new FollowUpAnswerRequest("UNKNOWN")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));

        assertThat(answerRepository.findByMemberId(MEMBER)).isEmpty();
    }

    /** 맞지 않는 답을 기록하면 30일 동안 다시 묻지 않아, 답할 수 있는데도 '확인 필요'로 남는다. */
    @Test
    void answer_that_does_not_fit_the_question_is_not_recorded() {
        saveMatch(150L, MatchStatus.NEEDS_INFO, List.of("sigunguCode"));

        assertThatThrownBy(() -> followUpService.answer(MEMBER, "flup_sigunguCode", new FollowUpAnswerRequest("99999")))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
                    assertThat(e.fieldErrors()).extracting(ApiException.FieldError::field).containsExactly("value");
                });

        assertThat(onboardingStore.allAnswers(MEMBER)).isEmpty();
        assertThat(followUpService.list(MEMBER).questions())
                .extracting(FollowUpQuestion::questionId).containsExactly("flup_sigunguCode");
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
