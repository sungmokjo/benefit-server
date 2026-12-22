package com.example.benefit.domain.eligibility.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse;
import com.example.benefit.domain.eligibility.dto.PolicyEligibilityResponse;
import com.example.benefit.domain.eligibility.service.EligibilityService;
import com.example.benefit.domain.eligibility.service.EligibilitySummaryService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "판정", description = "신청 가능성 판정 결과와 근거")
@RestController
@RequiredArgsConstructor
public class EligibilityController {

    private final EligibilitySummaryService summaryService;
    private final EligibilityService eligibilityService;

    /** API-028 판정 요약·진행 상태 (회원) */
    @GetMapping("/api/v1/me/eligibility/summary")
    public ApiResponse<EligibilitySummaryResponse> summary(@CurrentMemberId Long memberId) {
        return ApiResponse.of(summaryService.summary(memberId));
    }

    /** API-029 정책별 조건 판정·근거 (회원) */
    @GetMapping("/api/v1/me/policies/{policyId}/eligibility")
    public ApiResponse<PolicyEligibilityResponse> policyEligibility(@CurrentMemberId Long memberId,
                                                                    @PathVariable Long policyId) {
        return ApiResponse.of(eligibilityService.policyEligibility(memberId, policyId));
    }
}
