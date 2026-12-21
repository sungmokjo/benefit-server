package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.onboarding.dto.OnboardingCompleteResponse;
import com.example.benefit.onboarding.dto.OnboardingProgressResponse;
import com.example.benefit.onboarding.dto.StepAnswersRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OnboardingServiceImpl} 검증 (API-013·015·016·017).
 */
@SpringBootTest
@Transactional
class OnboardingServiceImplTest {

    @Autowired
    private OnboardingService service;

    @Test
    void fresh_member_is_not_started_at_basic() {
        OnboardingProgressResponse p = service.getProgress(10L);

        assertThat(p.status()).isEqualTo(OnboardingStatus.NOT_STARTED);
        assertThat(p.currentStep()).isEqualTo(OnboardingStep.BASIC);
        assertThat(p.steps()).allMatch(s -> !s.answered());
    }

    @Test
    void saving_a_step_advances_progress_and_current_step() {
        service.saveStep(10L, OnboardingStep.BASIC, new StepAnswersRequest(Map.of("regionCode", "11110")));

        OnboardingProgressResponse p = service.getProgress(10L);
        assertThat(p.status()).isEqualTo(OnboardingStatus.IN_PROGRESS);
        assertThat(p.currentStep()).isEqualTo(OnboardingStep.HOUSEHOLD); // 첫 미응답
        assertThat(p.steps()).filteredOn(s -> s.step() == OnboardingStep.BASIC)
                .singleElement()
                .satisfies(s -> assertThat(s.answered()).isTrue());
    }

    @Test
    void complete_marks_completed_and_returns_job() {
        service.saveStep(10L, OnboardingStep.BASIC, new StepAnswersRequest(Map.of("regionCode", "11110")));

        OnboardingCompleteResponse c = service.complete(10L, null);

        assertThat(c.jobId()).startsWith("elg_");
        assertThat(c.segment()).isEqualTo(Segment.DEFAULT);
        assertThat(service.getProgress(10L).status()).isEqualTo(OnboardingStatus.COMPLETED);
    }

    @Test
    void questions_are_served() {
        assertThat(service.getQuestions().steps()).isNotEmpty();
    }
}
