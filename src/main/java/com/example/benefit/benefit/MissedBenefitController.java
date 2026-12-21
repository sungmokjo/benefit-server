package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.MissedBenefitsResponse;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 놓친 혜택·모집 예정 API — 혜택 탐색(회원, 2단계) / 담당: 박정혁.
 * API-037 GET /api/v1/me/missed-benefits.
 */
@RestController
@RequestMapping("/api/v1/me/missed-benefits")
public class MissedBenefitController {

    private final MissedBenefitService missedBenefitService;

    public MissedBenefitController(MissedBenefitService missedBenefitService) {
        this.missedBenefitService = missedBenefitService;
    }

    /** API-037: 놓친 혜택·모집 예정. */
    @GetMapping
    public ApiResponse<MissedBenefitsResponse> missedBenefits() {
        return ApiResponse.of(missedBenefitService.getMissedBenefits(CurrentMember.id()));
    }
}
