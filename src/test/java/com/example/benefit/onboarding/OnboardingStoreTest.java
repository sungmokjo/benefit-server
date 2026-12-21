package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 공유 저장소 {@link OnboardingStore} 검증 (설계 5.4): 암호화 저장·상태전이·조립.
 */
@SpringBootTest
@Transactional
class OnboardingStoreTest {

    @Autowired
    private OnboardingStore store;

    @Autowired
    private MemberOnboardingRepository onboardingRepo;

    @Autowired
    private MemberOnboardingAnswerRepository answerRepo;

    @Test
    void save_step_persists_encrypted_and_marks_in_progress() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110", "income", "UNKNOWN"));

        assertThat(store.header(10L).status()).isEqualTo(OnboardingStatus.IN_PROGRESS);
        assertThat(store.answeredSteps(10L)).containsExactly(OnboardingStep.BASIC);
        assertThat(store.allAnswers(10L).get(OnboardingStep.BASIC)).containsEntry("regionCode", "11110");
        // 저장 컬럼은 평문이 아니다
        assertThat(answerRepo.findByMemberIdAndStep(10L, OnboardingStep.BASIC).orElseThrow().getAnswersEnc())
                .doesNotContain("11110");
    }

    @Test
    void save_step_replaces_same_step_without_duplicate_rows() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110"));
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "48170"));

        assertThat(answerRepo.findByMemberId(10L)).hasSize(1);
        assertThat(store.allAnswers(10L).get(OnboardingStep.BASIC)).containsEntry("regionCode", "48170");
    }

    @Test
    void empty_answers_still_counts_as_answered() {
        store.saveStep(10L, OnboardingStep.HOUSEHOLD, Map.of());

        assertThat(store.answeredSteps(10L)).contains(OnboardingStep.HOUSEHOLD);
    }

    @Test
    void complete_is_idempotent_and_keeps_first_completed_at() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110"));
        store.complete(10L);
        OffsetDateTime first = onboardingRepo.findById(10L).orElseThrow().getCompletedAt();

        store.complete(10L);

        assertThat(first).isNotNull();
        assertThat(onboardingRepo.findById(10L).orElseThrow().getCompletedAt()).isEqualTo(first);
        assertThat(store.header(10L).status()).isEqualTo(OnboardingStatus.COMPLETED);
    }

    @Test
    void header_defaults_for_unknown_member() {
        assertThat(store.header(77L))
                .isEqualTo(new OnboardingStore.Header(OnboardingStatus.NOT_STARTED, Segment.DEFAULT, null));
    }
}
