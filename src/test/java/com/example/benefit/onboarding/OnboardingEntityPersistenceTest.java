package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 온보딩 엔티티·리포지토리 영속화 검증 (ONB-03). H2로 전체 컨텍스트를 띄워 매핑·파생 쿼리·제약을 확인한다.
 */
@SpringBootTest
@Transactional
class OnboardingEntityPersistenceTest {

    @Autowired
    private MemberOnboardingRepository onboardingRepo;

    @Autowired
    private MemberOnboardingAnswerRepository answerRepo;

    @Test
    void header_persists_with_status_and_timestamps() {
        MemberOnboardingEntity saved = onboardingRepo.save(MemberOnboardingEntity.create(10L));

        assertThat(saved.getMemberId()).isEqualTo(10L);
        assertThat(saved.getStatus()).isEqualTo(OnboardingStatus.NOT_STARTED);
        assertThat(saved.getUpdatedAt()).isNotNull();
    }

    @Test
    void answer_persists_and_is_found_by_member_and_step() {
        answerRepo.save(MemberOnboardingAnswerEntity.create(10L, OnboardingStep.BASIC, "ENC"));

        assertThat(answerRepo.findByMemberIdAndStep(10L, OnboardingStep.BASIC))
                .get()
                .satisfies(e -> assertThat(e.getAnswersEnc()).isEqualTo("ENC"));
    }

    @Test
    void answers_are_member_scoped() {
        answerRepo.save(MemberOnboardingAnswerEntity.create(10L, OnboardingStep.BASIC, "ENC"));
        answerRepo.save(MemberOnboardingAnswerEntity.create(99L, OnboardingStep.BASIC, "ENC2"));

        assertThat(answerRepo.findByMemberId(10L)).hasSize(1);
    }

    @Test
    void duplicate_member_step_violates_unique_constraint() {
        answerRepo.save(MemberOnboardingAnswerEntity.create(10L, OnboardingStep.BASIC, "ENC"));

        assertThatThrownBy(() -> answerRepo.saveAndFlush(
                MemberOnboardingAnswerEntity.create(10L, OnboardingStep.BASIC, "DUP")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
