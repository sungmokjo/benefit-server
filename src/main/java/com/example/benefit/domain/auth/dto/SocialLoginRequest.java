package com.example.benefit.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** API-005, API-113 */
public record SocialLoginRequest(
        @NotBlank String authorizationCode,
        @NotBlank String redirectUri,
        @NotBlank String state
) {
}
