package com.example.benefit.domain.auth.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.domain.auth.dto.AccountResponse;
import com.example.benefit.domain.auth.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 계정 API: API-112 (회원 전용).
 */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    /** API-112 계정 정보 조회 */
    @GetMapping("/account")
    public ApiResponse<AccountResponse> account() {
        return ApiResponse.of(accountService.get(CurrentMember.id()));
    }
}
