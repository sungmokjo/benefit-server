package com.example.benefit.domain.auth.service;

/**
 * 로그인 응답에 넣을 온보딩 상태와 재동의 필요 여부.
 * 동의(ONB-02)·상황 입력(ONB-03) 담당 쪽에서 이 인터페이스를 구현한 빈을 등록하면 그걸 쓴다.
 * 구현이 없으면 {@link #DEFAULT}(CONSENT_REQUIRED, 재동의 불필요)를 쓴다.
 */
public interface MemberOnboardingReader {

    MemberOnboardingReader DEFAULT = new MemberOnboardingReader() {
        @Override
        public LoginOnboardingStatus onboardingStatus(Long memberId) {
            return LoginOnboardingStatus.CONSENT_REQUIRED;
        }

        @Override
        public boolean reconsentRequired(Long memberId) {
            return false;
        }
    };

    LoginOnboardingStatus onboardingStatus(Long memberId);

    boolean reconsentRequired(Long memberId);
}
