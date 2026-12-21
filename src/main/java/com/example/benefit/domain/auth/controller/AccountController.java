package com.example.benefit.domain.auth.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.domain.auth.dto.AccountResponse;
import com.example.benefit.domain.auth.dto.SocialLinkResponse;
import com.example.benefit.domain.auth.dto.SocialLoginRequest;
import com.example.benefit.domain.auth.service.AccountService;
import com.example.benefit.domain.auth.service.SocialAuthService;
import com.example.benefit.domain.member.entity.SocialProvider;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 계정 관리 API: API-112~114 (회원 전용, /api/v1/me/**).
 */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;
    private final SocialAuthService socialAuthService;

    /** API-112 계정 정보 조회 */
    @GetMapping("/account")
    public ApiResponse<AccountResponse> account() {
        return ApiResponse.of(accountService.get(CurrentMember.id()));
    }

    /** API-113 소셜 계정 연결 */
    @PostMapping("/social-links/{provider}")
    public ResponseEntity<ApiResponse<SocialLinkResponse>> link(
            @PathVariable String provider, @Valid @RequestBody SocialLoginRequest request) {
        SocialLinkResponse linked = socialAuthService.link(CurrentMember.id(), SocialProvider.from(provider), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(linked));
    }

    /** API-114 소셜 계정 연결 해제 */
    @DeleteMapping("/social-links/{provider}")
    public ResponseEntity<Void> unlink(@PathVariable String provider) {
        socialAuthService.unlink(CurrentMember.id(), SocialProvider.from(provider));
        return ResponseEntity.noContent().build();
    }
}
