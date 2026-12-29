package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.InputType;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Option;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Question;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.ShowIf;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.StepQuestions;
import com.example.benefit.onboarding.dto.StepAnswersRequest;
import com.example.benefit.profile.ProfileService;
import com.example.benefit.profile.dto.ProfileUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 상황 입력 질문(API-015): BASIC 외 단계는 판정 필드 카탈로그에서 만들고(키·선택지 값 일치),
 * 민감 항목은 표시하고 동의 없이는 저장하지 않는다(API-016·019).
 */
@SpringBootTest
@Transactional
class OnboardingQuestionsTest {

    @Autowired OnboardingService onboardingService;
    @Autowired ProfileService profileService;
    @Autowired OnboardingStore store;
    @Autowired FollowUpQuestionCatalog catalog;
    @Autowired ConsentRepository consentRepository;

    @Test
    void every_step_has_questions_matching_the_judgment_catalog() {
        assertThat(keys(OnboardingStep.BASIC)).containsExactly("birthYearMonth", "regionCode", "gender");
        assertThat(keys(OnboardingStep.HOUSEHOLD)).containsExactly("householdSize", "householdType", "separateHousehold");
        assertThat(keys(OnboardingStep.EDUCATION)).containsExactly(
                "educationLevel", "enrollmentStatus", "schoolType", "grade");
        assertThat(keys(OnboardingStep.ECONOMY)).containsExactly(
                "householdMonthlyIncome", "welfareStatus", "recognizedIncome", "assetRange", "kosafBracket");
        assertThat(keys(OnboardingStep.EMPLOYMENT)).containsExactly("employmentStatus", "employmentStartYearMonth", "workField");
        assertThat(keys(OnboardingStep.HOUSING)).containsExactly("housingType", "homeless", "monthlyRentRange");
        assertThat(keys(OnboardingStep.OTHER))
                .containsExactly("maritalStatus", "childCount", "youngestChildBirthYearMonth", "disability", "veteran", "multicultural", "northKoreanDefector",
                        "pregnancyStatus");

        assertThat(question(OnboardingStep.HOUSEHOLD, "householdSize").inputType()).isEqualTo(InputType.NUMBER);
        assertThat(question(OnboardingStep.ECONOMY, "householdMonthlyIncome").inputType()).isEqualTo(InputType.AMOUNT);
        assertThat(question(OnboardingStep.EMPLOYMENT, "employmentStatus").options()).extracting(Option::value)
                .containsExactly("EMPLOYED", "SEEKING", "NOT_SEEKING", "SELF_EMPLOYED");
        assertThat(question(OnboardingStep.EDUCATION, "grade").inputType()).isEqualTo(InputType.NUMBER);
        assertThat(question(OnboardingStep.EMPLOYMENT, "employmentStartYearMonth").inputType())
                .isEqualTo(InputType.YEAR_MONTH);
        // 학교 유형 코드는 판정(ConditionEvaluator)·분류(SegmentClassifier)가 읽는 값과 같아야 한다
        assertThat(question(OnboardingStep.EDUCATION, "schoolType").options()).extracting(Option::value)
                .contains("JUNIOR_COLLEGE", "UNIVERSITY", "GRADUATE_SCHOOL", "CYBER_UNIVERSITY");
        assertThat(question(OnboardingStep.EMPLOYMENT, "workField").options()).extracting(Option::value)
                .containsExactly("FARMING", "BUSINESS", "ART", "NONE");
        // 수급 여부 코드는 규칙 파일(RuleField)에 적는 값과 같아야 한다
        assertThat(question(OnboardingStep.ECONOMY, "welfareStatus").options()).extracting(Option::value)
                .containsExactly("LIVELIHOOD_OR_MEDICAL", "HOUSING_OR_EDUCATION", "NEAR_POOR", "NONE");
        assertThat(question(OnboardingStep.OTHER, "youngestChildBirthYearMonth").inputType()).isEqualTo(InputType.YEAR_MONTH);
        // 조손가구가 다 큰 자녀의 나이를 적으면 손주에게 맞는 정책을 찾지 못한다
        assertThat(question(OnboardingStep.OTHER, "youngestChildBirthYearMonth").label()).contains("손주");
        assertThat(question(OnboardingStep.HOUSING, "homeless").options()).extracting(Option::value)
                .containsExactly("true", "false");
        assertThat(question(OnboardingStep.OTHER, "maritalStatus").sensitive()).isFalse();
        assertThat(question(OnboardingStep.OTHER, "disability").sensitive()).isTrue();
        // 임신·출산은 건강 정보다. 코드는 규칙 파일(RuleField)에 적는 값과 같아야 한다
        assertThat(question(OnboardingStep.OTHER, "pregnancyStatus").sensitive()).isTrue();
        assertThat(question(OnboardingStep.OTHER, "pregnancyStatus").options()).extracting(Option::value)
                .containsExactly("PREGNANT", "AFTER_BIRTH", "AFTER_LOSS", "PREPARING", "NONE", "DECLINED");

        for (OnboardingStep step : OnboardingStep.values()) {
            if (step != OnboardingStep.BASIC) {
                assertThat(keys(step)).allSatisfy(key -> assertThat(catalog.has(key)).isTrue());
            }
        }
    }

    @Test
    void sensitive_answers_need_consent() {
        long memberId = 101L;
        assertThatThrownBy(() -> onboardingService.saveStep(memberId, OnboardingStep.OTHER,
                new StepAnswersRequest(Map.of("maritalStatus", "SINGLE", "disability", "true"))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.SENSITIVE_CONSENT_REQUIRED));
        assertThatThrownBy(() -> profileService.updateProfile(memberId, new ProfileUpdateRequest(Map.of(
                "HOUSEHOLD", Map.of("householdSize", 3),
                "OTHER", Map.of("veteran", "false")))))
                .isInstanceOf(ApiException.class);
        assertThat(store.allAnswers(memberId)).isEmpty();

        // 민감 항목이 없으면 동의 없이도 저장된다
        onboardingService.saveStep(memberId, OnboardingStep.OTHER, new StepAnswersRequest(Map.of("maritalStatus", "SINGLE")));
        assertThat(store.allAnswers(memberId).get(OnboardingStep.OTHER)).containsEntry("maritalStatus", "SINGLE");

        consentRepository.append(memberId, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 1), true, LocalDateTime.now());
        onboardingService.saveStep(memberId, OnboardingStep.OTHER,
                new StepAnswersRequest(Map.of("maritalStatus", "SINGLE", "disability", "true")));
        assertThat(store.allAnswers(memberId).get(OnboardingStep.OTHER)).containsEntry("disability", "true");
    }

    /** 예전 문구에 동의한 회원의 임신·출산 답은 받지 않는다. 이미 동의했다고 알고 있으므로 다시 동의해야 하는 까닭을 알려 준다. */
    @Test
    void an_item_added_to_the_consent_later_needs_consent_again() {
        long memberId = 103L;
        consentRepository.append(memberId, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 1), true, LocalDateTime.now());
        Map<String, Object> answers = Map.of("disability", "true", "pregnancyStatus", "NONE");

        assertThatThrownBy(() -> onboardingService.saveStep(memberId, OnboardingStep.OTHER, new StepAnswersRequest(answers)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(ErrorCode.SENSITIVE_CONSENT_REQUIRED);
                    assertThat(e.fieldErrors()).extracting(ApiException.FieldError::field).containsExactly("pregnancyStatus");
                    assertThat(e.fieldErrors().getFirst().message()).contains("다시 동의", "응답 안 함");
                });

        consentRepository.append(memberId, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 29), true, LocalDateTime.now());
        onboardingService.saveStep(memberId, OnboardingStep.OTHER, new StepAnswersRequest(answers));
        assertThat(store.allAnswers(memberId).get(OnboardingStep.OTHER)).isEqualTo(answers);
    }

    /** 화면은 고른 답을 되돌릴 수 없다. 동의하지 않은 회원도 '응답 안 함'을 골라 다음 단계로 갈 수 있어야 한다. */
    @Test
    void sensitive_questions_offer_declined_which_is_saved_without_consent() {
        for (String key : List.of("disability", "veteran", "multicultural", "northKoreanDefector")) {
            assertThat(question(OnboardingStep.OTHER, key).options())
                    .containsExactly(new Option("true", "예"), new Option("false", "아니요"),
                            new Option("DECLINED", "응답 안 함"));
        }
        assertThat(question(OnboardingStep.HOUSING, "homeless").options()).extracting(Option::value)
                .doesNotContain("DECLINED");

        long memberId = 102L;
        onboardingService.saveStep(memberId, OnboardingStep.OTHER, new StepAnswersRequest(
                Map.of("maritalStatus", "SINGLE", "disability", "DECLINED", "veteran", "UNKNOWN")));
        assertThat(store.allAnswers(memberId).get(OnboardingStep.OTHER))
                .containsEntry("maritalStatus", "SINGLE").containsEntry("disability", "DECLINED");

        profileService.updateProfile(memberId, new ProfileUpdateRequest(Map.of("OTHER", Map.of("veteran", "DECLINED"))));
        assertThat(store.allAnswers(memberId).get(OnboardingStep.OTHER)).containsOnly(Map.entry("veteran", "DECLINED"));

        // 실제 답이 섞여 있으면 그 항목만 짚어 거부한다
        assertThatThrownBy(() -> onboardingService.saveStep(memberId, OnboardingStep.OTHER,
                new StepAnswersRequest(Map.of("disability", "DECLINED", "multicultural", "false"))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(ErrorCode.SENSITIVE_CONSENT_REQUIRED);
                    assertThat(e.fieldErrors()).extracting(ApiException.FieldError::field).containsExactly("multicultural");
                    assertThat(e.fieldErrors().getFirst().message()).contains("응답 안 함");
                });
    }

    @Test
    void conditional_questions_say_when_to_show_them() {
        // 졸업한 사람에게도 학교 유형은 묻고(판정 근거에 '4년제 대학 졸업'으로 쓴다), 학년은 다니는 중일 때만 묻는다
        assertThat(question(OnboardingStep.EDUCATION, "schoolType").showIf())
                .isEqualTo(new ShowIf("enrollmentStatus", List.of("ENROLLED", "ON_LEAVE", "GRADUATING", "GRADUATED")));
        assertThat(question(OnboardingStep.EDUCATION, "grade").showIf())
                .isEqualTo(new ShowIf("enrollmentStatus", List.of("ENROLLED", "ON_LEAVE", "GRADUATING")));
        assertThat(question(OnboardingStep.EMPLOYMENT, "employmentStartYearMonth").showIf())
                .isEqualTo(new ShowIf("employmentStatus", List.of("EMPLOYED")));
        assertThat(question(OnboardingStep.HOUSING, "monthlyRentRange").showIf())
                .isEqualTo(new ShowIf("housingType", List.of("MONTHLY_RENT")));

        List<String> conditional = new ArrayList<>();
        for (StepQuestions step : onboardingService.getQuestions().steps()) {
            List<String> before = new ArrayList<>();
            for (Question question : step.questions()) {
                ShowIf showIf = question.showIf();
                if (showIf != null) {
                    conditional.add(question.key());
                    // 기준 질문은 같은 단계에서 먼저 묻고, 조건 값은 그 질문에서 실제로 고를 수 있어야 한다
                    assertThat(before).contains(showIf.field());
                    assertThat(question(step.step(), showIf.field()).options()).extracting(Option::value)
                            .containsAll(showIf.in());
                }
                before.add(question.key());
            }
        }
        assertThat(conditional).containsExactlyInAnyOrder(
                "schoolType", "grade", "employmentStartYearMonth", "monthlyRentRange");
    }

    private List<String> keys(OnboardingStep step) {
        return step(step).questions().stream().map(Question::key).toList();
    }

    private Question question(OnboardingStep step, String key) {
        return step(step).questions().stream().filter(q -> q.key().equals(key)).findFirst().orElseThrow();
    }

    private StepQuestions step(OnboardingStep step) {
        return onboardingService.getQuestions().steps().stream().filter(s -> s.step() == step).findFirst().orElseThrow();
    }
}
