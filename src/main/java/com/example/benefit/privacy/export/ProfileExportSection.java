package com.example.benefit.privacy.export;

import com.example.benefit.onboarding.OnboardingStore;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 내보내기: 상황 입력(온보딩) 응답 — 단계 → (질문 key → 값). */
@Component
class ProfileExportSection implements PrivacyExportSection {

    private final OnboardingStore onboardingStore;

    ProfileExportSection(OnboardingStore onboardingStore) {
        this.onboardingStore = onboardingStore;
    }

    @Override
    public String name() {
        return "profile";
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public Object export(Long memberId) {
        Map<String, Object> out = new LinkedHashMap<>();
        onboardingStore.allAnswers(memberId).forEach((step, answers) -> out.put(step.name(), answers));
        return out;
    }
}
