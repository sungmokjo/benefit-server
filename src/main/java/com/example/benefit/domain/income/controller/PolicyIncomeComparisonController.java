package com.example.benefit.domain.income.controller;

import com.example.benefit.domain.income.dto.PolicyIncomeComparisonResponse;
import com.example.benefit.domain.income.service.PolicyIncomeComparisonService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PolicyIncomeComparisonController {

    private final PolicyIncomeComparisonService comparisonService;

    /** API-033 정책별 소득 기준 대조 (회원). policyIds가 없으면 관심 정책 */
    @GetMapping("/api/v1/me/income/policy-comparison")
    public ApiResponse<PolicyIncomeComparisonResponse> compare(@CurrentMemberId Long memberId,
                                                               @RequestParam(required = false) String policyIds) {
        return ApiResponse.of(comparisonService.compare(memberId, policyIds));
    }
}
