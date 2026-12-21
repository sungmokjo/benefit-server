package com.example.benefit.benefit;

import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.security.CurrentMember;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 맞춤 혜택 API — 혜택 탐색(회원) / 담당: 박정혁.
 * API-034 GET /api/v1/me/benefits.
 */
@RestController
@RequestMapping("/api/v1/me/benefits")
public class BenefitController {

    private static final int MAX_SIZE = 50;

    private final BenefitService benefitService;

    public BenefitController(BenefitService benefitService) {
        this.benefitService = benefitService;
    }

    /** API-034: 내 맞춤 혜택 목록. */
    @GetMapping
    public ApiResponse<List<PolicyCard>> myBenefits(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        Long memberId = CurrentMember.id();
        List<PolicyCard> items = benefitService.myBenefits(memberId, p, s);
        return ApiResponse.of(items, PageMeta.of(p, s, benefitService.count(memberId)));
    }
}
