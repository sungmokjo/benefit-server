package com.example.benefit.domain.auth.dto;

import com.example.benefit.domain.auth.service.LoginOnboardingStatus;

/** API-006 */
public record SocialSignupResponse(String accessToken, String tokenType, long expiresIn, Long userId,
                                   LoginOnboardingStatus onboardingStatus) {
}
