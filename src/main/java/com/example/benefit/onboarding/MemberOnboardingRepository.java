package com.example.benefit.onboarding;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 온보딩 진행 헤더 리포지토리 (ONB-03). 키는 {@code member_id}.
 */
public interface MemberOnboardingRepository extends JpaRepository<MemberOnboardingEntity, Long> {
}
