package com.example.benefit.domain.consent.service;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.domain.auth.service.LoginOnboardingStatus;
import com.example.benefit.domain.auth.service.MemberOnboardingReader;
import com.example.benefit.onboarding.OnboardingStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 로그인한 뒤 보낼 화면(API-005): 필수 동의 전이면 약관, 상황 입력을 마치기 전이면 상황 입력, 마쳤으면 결과. */
@Component
@RequiredArgsConstructor
class ConsentOnboardingReader implements MemberOnboardingReader {

    private final ConsentService consentService;
    private final OnboardingStore onboardingStore;

    @Override
    public LoginOnboardingStatus onboardingStatus(Long memberId) {
        if (!consentService.hasAgreedMandatory(memberId)) {
            return LoginOnboardingStatus.CONSENT_REQUIRED;
        }
        return onboardingStore.header(memberId).status() == OnboardingStatus.COMPLETED
                ? LoginOnboardingStatus.COMPLETED : LoginOnboardingStatus.IN_PROGRESS;
    }

    @Override
    public boolean reconsentRequired(Long memberId) {
        return consentService.myConsents(memberId).reconsentRequired();
    }
}
