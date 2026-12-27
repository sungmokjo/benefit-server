package com.example.benefit.domain.consent.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.auth.service.LoginOnboardingStatus;
import com.example.benefit.domain.auth.service.MemberOnboardingReader;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.support.ApiTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 로그인한 뒤 보낼 화면. */
class ConsentOnboardingReaderTest extends ApiTestSupport {

    @Autowired
    MemberOnboardingReader reader;

    @Autowired
    OnboardingStore onboardingStore;

    @Test
    void 필수_동의_전이면_약관_화면이다() {
        assertThat(reader.onboardingStatus(1L)).isEqualTo(LoginOnboardingStatus.CONSENT_REQUIRED);
        agree(1L, "TERMS", "SENSITIVE");
        completeOnboarding(1L);
        assertThat(reader.onboardingStatus(1L)).isEqualTo(LoginOnboardingStatus.CONSENT_REQUIRED);
        assertThat(reader.reconsentRequired(1L)).isFalse();
    }

    @Test
    void 필수_동의를_마치면_상황_입력_상태를_따른다() {
        agree(1L, "TERMS", "PRIVACY_REQUIRED");
        assertThat(reader.onboardingStatus(1L)).as("시작 전").isEqualTo(LoginOnboardingStatus.IN_PROGRESS);
        onboardingStore.saveStep(1L, OnboardingStep.BASIC, Map.of("birthYearMonth", "2004-03"));
        assertThat(reader.onboardingStatus(1L)).as("입력 중").isEqualTo(LoginOnboardingStatus.IN_PROGRESS);
        onboardingStore.complete(1L);
        assertThat(reader.onboardingStatus(1L)).isEqualTo(LoginOnboardingStatus.COMPLETED);
    }

    @Test
    void 필수_약관이_새로_나오면_재동의가_필요하다() {
        agree(1L, "TERMS", "PRIVACY_REQUIRED");
        completeOnboarding(1L);
        jdbcClient.sql("""
                INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
                SELECT consent_type, DATE '2026-12-15', title, mandatory, summary, purpose, collected_items, retention, DATE '2026-12-15'
                  FROM consent_terms WHERE consent_type = 'TERMS' AND version = DATE '2026-12-01'
                """).update();

        assertThat(reader.onboardingStatus(1L)).isEqualTo(LoginOnboardingStatus.COMPLETED);
        assertThat(reader.reconsentRequired(1L)).isTrue();
    }
}
