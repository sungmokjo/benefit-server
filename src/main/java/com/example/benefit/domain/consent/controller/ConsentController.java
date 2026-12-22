package com.example.benefit.domain.consent.controller;

import com.example.benefit.domain.consent.dto.ConsentUpdateRequest;
import com.example.benefit.domain.consent.dto.ConsentUpdateResponse;
import com.example.benefit.domain.consent.dto.MyConsentsResponse;
import com.example.benefit.domain.consent.dto.TermsResponse;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "약관·동의", description = "약관·동의 항목과 내 동의 현황·변경")
@RestController
@RequiredArgsConstructor
public class ConsentController {

    private final ConsentService consentService;

    /** API-010 약관·동의 항목 조회 (공개) */
    @GetMapping("/api/v1/terms")
    public ApiResponse<TermsResponse> getTerms() {
        return ApiResponse.of(consentService.terms());
    }

    /** API-011 내 동의 현황 (회원) */
    @GetMapping("/api/v1/me/consents")
    public ApiResponse<MyConsentsResponse> getMyConsents(@CurrentMemberId Long memberId) {
        return ApiResponse.of(consentService.myConsents(memberId));
    }

    /** API-012 동의 변경 (회원) */
    @PutMapping("/api/v1/me/consents")
    public ApiResponse<ConsentUpdateResponse> updateConsents(@CurrentMemberId Long memberId,
                                                             @Valid @RequestBody ConsentUpdateRequest request) {
        return ApiResponse.of(consentService.update(memberId, request));
    }
}
