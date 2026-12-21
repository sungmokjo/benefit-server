package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 온보딩 단계 응답 리포지토리 (ONB-03).
 */
public interface MemberOnboardingAnswerRepository extends JpaRepository<MemberOnboardingAnswerEntity, Long> {

    /** 회원의 모든 단계 응답. */
    List<MemberOnboardingAnswerEntity> findByMemberId(Long memberId);

    /** 회원·단계 단건(upsert·조회용). */
    Optional<MemberOnboardingAnswerEntity> findByMemberIdAndStep(Long memberId, OnboardingStep step);
}
