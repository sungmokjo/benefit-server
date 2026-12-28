package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyFiltersResponse;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.web.BrowserCache;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 정책 필터 코드 API — 혜택 탐색(공개) / 담당: 박정혁.
 * API-117 GET /api/v1/codes/policy-filters.
 */
@RestController
@RequestMapping("/api/v1/codes/policy-filters")
public class PolicyFilterController {

    private final PolicyFilterService policyFilterService;

    public PolicyFilterController(PolicyFilterService policyFilterService) {
        this.policyFilterService = policyFilterService;
    }

    /** API-117: 정책 필터 코드. */
    @BrowserCache(seconds = 300)
    @GetMapping
    public ApiResponse<PolicyFiltersResponse> filters() {
        return ApiResponse.of(policyFilterService.getFilters());
    }
}
