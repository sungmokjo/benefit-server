package com.example.benefit.domain.income.controller;

import com.example.benefit.domain.income.dto.PolicyIncomeComparisonRequest;
import com.example.benefit.domain.income.dto.PolicyIncomeComparisonResponse;
import jakarta.validation.Valid;
import com.example.benefit.domain.income.service.PolicyIncomeComparisonService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "소득", description = "소득 비율 계산, 기준중위소득 표, 정책별 소득 기준 대조")
@RestController
@RequiredArgsConstructor
public class PolicyIncomeComparisonController {

    private final PolicyIncomeComparisonService comparisonService;

    /**
     * API-033 정책별 소득 기준 대조 (회원)
     *
     * @param policyIds 대조할 정책 ID, 쉼표로 구분(최대 20개). 없으면 관심 정책
     */
    @GetMapping("/api/v1/me/income/policy-comparison")
    public ApiResponse<PolicyIncomeComparisonResponse> compare(@CurrentMemberId Long memberId,
                                                               @RequestParam(required = false) String policyIds) {
        return ApiResponse.of(comparisonService.compare(memberId, policyIds));
    }

    /** API-033 입력값으로 정책별 소득 기준 대조 (회원, 넣지 않은 값은 프로필 값) */
    @PostMapping("/api/v1/me/income/policy-comparison")
    public ApiResponse<PolicyIncomeComparisonResponse> compareWith(@CurrentMemberId Long memberId,
                                                                   @Valid @RequestBody PolicyIncomeComparisonRequest request) {
        return ApiResponse.of(comparisonService.compare(memberId, request));
    }
}
