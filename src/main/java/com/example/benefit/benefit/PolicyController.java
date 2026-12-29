package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyDetailResponse;
import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.common.web.BrowserCache;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 정책 조회 API — 혜택 탐색(공개) / 담당: 박정혁.
 * API-035 상세, API-116 대상별, API-036 전체 검색.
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
    @BrowserCache(seconds = 300, variesByMember = true)
    @GetMapping("/api/v1/policies/{policyId}")
    public ApiResponse<PolicyDetailResponse> detail(@PathVariable Long policyId) {
        return ApiResponse.of(policyService.getDetail(policyId, CurrentMember.idOrNull()));
    }

    /**
     * API-036: 전체 정책 검색(공개). 모든 필터는 선택. 정렬 기본값은 최신 등록순.
     * nameOnly=true면 keyword를 정책 이름에서만 찾고 이름이 가까운 순서로 준다(받은 지원 고르기). 이때 sort는 보지 않는다.
     */
    @BrowserCache(seconds = 300, variesByMember = true)
    @GetMapping("/api/v1/policies")
    public ApiResponse<List<PolicyCard>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Category category,
            @RequestParam(required = false) PolicyType policyType,
            @RequestParam(required = false) String regionCode,
            @RequestParam(required = false) Segment segment,
            @RequestParam(defaultValue = "false") boolean nameOnly,
            @RequestParam(defaultValue = "LATEST") PolicySort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        PolicySearchQuery query = new PolicySearchQuery(keyword, category, policyType, regionCode, segment, nameOnly);
        List<PolicyCard> items = policyService.search(query, CurrentMember.idOrNull(), sort, p, s);
        return ApiResponse.of(items, PageMeta.of(p, s, policyService.countSearch(query)));
    }

    /** API-116: 대상(세그먼트)별 정책 모아보기. */
    @BrowserCache(seconds = 300, variesByMember = true)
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
