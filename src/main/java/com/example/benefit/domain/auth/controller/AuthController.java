package com.example.benefit.domain.auth.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.domain.auth.dto.ReauthRequest;
import com.example.benefit.domain.auth.dto.ReauthResponse;
import com.example.benefit.domain.auth.dto.SocialLoginRequest;
import com.example.benefit.domain.auth.dto.SocialLoginResponse;
import com.example.benefit.domain.auth.dto.SocialSignupRequest;
import com.example.benefit.domain.auth.dto.SocialSignupResponse;
import com.example.benefit.domain.auth.dto.TokenResponse;
import com.example.benefit.domain.auth.event.MemberLoggedOutEvent;
import com.example.benefit.domain.auth.service.AuthResult;
import com.example.benefit.domain.auth.service.AuthTokenService;
import com.example.benefit.domain.auth.service.ReauthService;
import com.example.benefit.domain.auth.service.SocialAuthService;
import com.example.benefit.domain.member.entity.SocialProvider;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 인증 API (ONB-01): 카카오·네이버 소셜 로그인만 쓴다. API-005~009.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SocialAuthService socialAuthService;
    private final AuthTokenService tokenService;
    private final ReauthService reauthService;
    private final RefreshTokenCookies cookies;
    private final ApplicationEventPublisher eventPublisher;

    /** API-006 소셜 회원가입 완료 (경로가 /social/{provider}보다 구체적이라 먼저 매칭된다) */
    @PostMapping("/social/signup")
    public ResponseEntity<ApiResponse<SocialSignupResponse>> socialSignup(
            @Valid @RequestBody SocialSignupRequest request) {
        return withCookie(HttpStatus.CREATED, socialAuthService.signup(request));
    }

    /** API-005 소셜 로그인 (provider: kakao / naver) */
    @PostMapping("/social/{provider}")
    public ResponseEntity<ApiResponse<SocialLoginResponse>> socialLogin(
            @PathVariable String provider, @Valid @RequestBody SocialLoginRequest request) {
        AuthResult<SocialLoginResponse> result = socialAuthService.login(SocialProvider.from(provider), request);
        if (result.tokens() == null) {
            return ResponseEntity.ok(ApiResponse.of(result.body()));
        }
        return withCookie(HttpStatus.OK, result);
    }

    /** API-007 토큰 재발급 (Refresh 쿠키, 회전) */
    @PostMapping("/token/refresh")
    public ResponseEntity<ApiResponse<TokenResponse>> refresh(
            @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken) {
        AuthTokenService.IssuedTokens tokens = tokenService.rotate(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.issue(tokens))
                .body(ApiResponse.of(TokenResponse.of(tokens.accessToken(), tokens.expiresIn())));
    }

    /**
     * API-008 로그아웃 — 현재 기기의 Refresh 토큰을 폐기하고 쿠키를 지운다.
     * 앱은 X-Push-Token 헤더로 이 기기의 푸시 토큰을 보내면 그 토큰도 지운다(API-056 처리 규칙).
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken,
            @RequestHeader(name = "X-Push-Token", required = false) String pushToken) {
        Long memberId = CurrentMember.id();
        tokenService.revoke(refreshToken, memberId);
        eventPublisher.publishEvent(new MemberLoggedOutEvent(memberId, pushToken));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear())
                .build();
    }

    /** API-009 재인증 (소셜 인가 코드로 본인 확인) */
    @PostMapping("/reauthenticate")
    public ApiResponse<ReauthResponse> reauthenticate(@Valid @RequestBody ReauthRequest request) {
        return ApiResponse.of(reauthService.reauthenticate(CurrentMember.id(), request));
    }

    private <T> ResponseEntity<ApiResponse<T>> withCookie(HttpStatus status, AuthResult<T> result) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookies.issue(result.tokens()))
                .body(ApiResponse.of(result.body()));
    }
}
