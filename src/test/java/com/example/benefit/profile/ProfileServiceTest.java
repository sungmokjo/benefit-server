package com.example.benefit.profile;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.profile.dto.ProfileResponse;
import com.example.benefit.profile.dto.ProfileUpdateRequest;
import com.example.benefit.profile.dto.ProfileUpdateResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link ProfileService} 검증 (API-018·019): 저장된 온보딩 응답을 읽고 수정한다.
 */
@SpringBootTest
@Transactional
class ProfileServiceTest {

    @Autowired
    private ProfileService service;

    @Autowired
    private OnboardingStore store;

    @Test
    void empty_profile_for_fresh_member() {
        ProfileResponse p = service.getProfile(10L);

        assertThat(p.onboardingStatus()).isEqualTo(OnboardingStatus.NOT_STARTED);
        assertThat(p.answers()).isEmpty();
        assertThat(p.segment()).isEqualTo(Segment.DEFAULT);
    }

    @Test
    void get_profile_returns_saved_answers_by_step_name() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110"));

        ProfileResponse p = service.getProfile(10L);
        assertThat(p.answers()).containsKey("BASIC");
        assertThat(p.answers().get("BASIC")).containsEntry("regionCode", "11110");
    }

    @Test
    void update_profile_persists_and_returns_job() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110"));

        ProfileUpdateResponse u = service.updateProfile(10L,
                new ProfileUpdateRequest(Map.of("HOUSEHOLD", Map.of("householdSize", 3))));

        assertThat(u.jobId()).startsWith("elg_");
        assertThat(service.getProfile(10L).answers()).containsKeys("BASIC", "HOUSEHOLD");
    }

    @Test
    void wrong_answer_in_one_step_saves_no_step() {
        assertThatThrownBy(() -> service.updateProfile(10L, new ProfileUpdateRequest(Map.of(
                "BASIC", Map.of("regionCode", "11110"),
                "HOUSEHOLD", Map.of("householdSize", 0)))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
                    assertThat(e.fieldErrors()).extracting(ApiException.FieldError::field).containsExactly("householdSize");
                });

        assertThat(store.allAnswers(10L)).isEmpty();
    }

    @Test
    void unknown_step_name_is_rejected_as_bad_request() {
        assertThatThrownBy(() -> service.updateProfile(10L,
                new ProfileUpdateRequest(Map.of("NOPE", Map.of("x", 1)))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
    }
}
