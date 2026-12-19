package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyDetailResponse;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.security.CurrentMember;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 정책 조회 API — 혜택 탐색(공개) / 담당: 박정혁.
 * API-035 GET /api/v1/policies/{policyId}, API-116 GET /api/v1/segments/{segment}/policies.
 * 공개 API지만 로그인 상태면 내 판정·관심 여부를 함께 준다(명세 2장).
 */
@RestController
public class PolicyController {

    private static final int MAX_SIZE = 50;

    private final PolicyService policyService;

    public PolicyController(PolicyService policyService) {
        this.policyService = policyService;
    }

    /** API-035: 정책 상세. */
    @GetMapping("/api/v1/policies/{policyId}")
    public ApiResponse<PolicyDetailResponse> detail(@PathVariable Long policyId) {
        return ApiResponse.of(policyService.getDetail(policyId, CurrentMember.idOrNull()));
    }

    /** API-116: 대상(세그먼트)별 정책 모아보기. */
    @GetMapping("/api/v1/segments/{segment}/policies")
    public ApiResponse<List<PolicyCard>> bySegment(
            @PathVariable Segment segment,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        List<PolicyCard> items = policyService.bySegment(segment, CurrentMember.idOrNull(), p, s);
        return ApiResponse.of(items, PageMeta.of(p, s, policyService.countBySegment(segment)));
    }
}
