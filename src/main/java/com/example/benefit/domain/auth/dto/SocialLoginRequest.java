package com.example.benefit.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** API-005. state는 네이버만 사용한다. */
public record SocialLoginRequest(
        @NotBlank String authorizationCode,
        @NotBlank String redirectUri,
        String state
) {
}
