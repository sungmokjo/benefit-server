package com.example.benefit.domain.member.controller;

import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.domain.auth.controller.RefreshTokenCookies;
import com.example.benefit.domain.auth.service.ReauthService;
import com.example.benefit.domain.member.dto.WithdrawalRequest;
import com.example.benefit.domain.member.service.WithdrawalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 탈퇴 API (PRF-02, S12, 회원 + 재인증) / 담당: 이다원.
 * API-026 DELETE /api/v1/me — 헤더 X-Reauth-Token(API-009에서 받은 5분 토큰) 필수.
 */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MemberController {

    private final WithdrawalService withdrawalService;
    private final RefreshTokenCookies cookies;

    /**
     * API-026: 회원 탈퇴. 성공하면 204와 함께 Refresh 쿠키를 지운다. 재인증 토큰이 없거나 만료면 401 REAUTH_REQUIRED.
     * 본문(선택): { "reason": "OTHER", "reasonDetail": "기타 입력" } — 탈퇴 이유는 회원과 연결하지 않고 통계로만 남긴다.
     */
    @DeleteMapping
    public ResponseEntity<Void> withdraw(
            @RequestHeader(name = ReauthService.HEADER, required = false) String reauthToken,
            @Valid @RequestBody(required = false) WithdrawalRequest request) {
        withdrawalService.withdraw(CurrentMember.id(), reauthToken, request);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear())
                .build();
    }
}
