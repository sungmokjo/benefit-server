package com.example.benefit.domain.auth.controller;

import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.auth.service.AuthTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Refresh 토큰 쿠키 (명세 2장): refresh_token, HttpOnly·Secure·SameSite=Strict, Path=/api/v1/auth, 14일.
 * 로컬에서 http로 테스트할 때는 benefit.auth.secure-cookie=false로 Secure를 끈다.
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenCookies {

    public static final String NAME = "refresh_token";
    private static final String PATH = "/api/v1/auth";

    private final AuthProperties properties;

    public String issue(AuthTokenService.IssuedTokens tokens) {
        return build(tokens.refreshToken(), tokens.refreshTokenTtl()).toString();
    }

    public String clear() {
        return build("", Duration.ZERO).toString();
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(properties.secureCookie())
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build();
    }
}
