package com.example.benefit.domain.eligibility.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import com.example.benefit.domain.eligibility.dto.EligibilityChangesResponse;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse;
import com.example.benefit.domain.eligibility.dto.PolicyEligibilityResponse;
import com.example.benefit.domain.eligibility.service.EligibilityChangeService;
import com.example.benefit.domain.eligibility.service.EligibilityService;
import com.example.benefit.domain.eligibility.service.EligibilitySummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class EligibilityController {

    private final EligibilitySummaryService summaryService;
    private final EligibilityService eligibilityService;
    private final EligibilityChangeService changeService;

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

    /** 판정 변경 이력 — 마이페이지 '최근 판정이 바뀐 정책' (회원, 노션 API 목록에 번호 없음) */
    @GetMapping("/api/v1/me/eligibility/changes")
    public ApiResponse<EligibilityChangesResponse> changes(@CurrentMemberId Long memberId) {
        return ApiResponse.of(changeService.recentChanges(memberId));
    }
}
