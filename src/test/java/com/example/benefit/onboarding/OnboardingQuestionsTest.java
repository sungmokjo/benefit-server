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
                "householdMonthlyIncome", "recognizedIncome", "assetRange", "kosafBracket");
        assertThat(keys(OnboardingStep.EMPLOYMENT)).containsExactly("employmentStatus", "employmentStartYearMonth");
        assertThat(keys(OnboardingStep.HOUSING)).containsExactly("housingType", "homeless", "monthlyRentRange");
        assertThat(keys(OnboardingStep.OTHER))
                .containsExactly("maritalStatus", "childCount", "disability", "veteran", "multicultural", "northKoreanDefector");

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
        assertThat(question(OnboardingStep.HOUSING, "homeless").options()).extracting(Option::value)
                .containsExactly("true", "false");
        assertThat(question(OnboardingStep.OTHER, "maritalStatus").sensitive()).isFalse();
        assertThat(question(OnboardingStep.OTHER, "disability").sensitive()).isTrue();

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
