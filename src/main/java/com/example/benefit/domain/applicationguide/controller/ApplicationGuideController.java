package com.example.benefit.domain.applicationguide.controller;

import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse;
import com.example.benefit.domain.applicationguide.service.ApplicationGuideService;
import com.example.benefit.global.response.ApiResponse;
import com.example.benefit.global.security.CurrentMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ApplicationGuideController {

    private final ApplicationGuideService applicationGuideService;

    /** API-041 신청 방법 안내 (공개, 로그인 시 관할 기관) */
    @GetMapping("/api/v1/policies/{policyId}/application-guide")
    public ApiResponse<ApplicationGuideResponse> getApplicationGuide(
            @PathVariable Long policyId,
            @CurrentMemberId(required = false) Long memberId) {
        return ApiResponse.of(applicationGuideService.getGuide(policyId, memberId));
    }
}
