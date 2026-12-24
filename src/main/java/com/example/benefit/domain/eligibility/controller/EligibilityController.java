package com.example.benefit.domain.eligibility.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.security.CurrentMemberId;
import com.example.benefit.domain.eligibility.dto.EligibilityChangesResponse;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse;
import com.example.benefit.domain.eligibility.dto.JudgedPoliciesResponse;
import com.example.benefit.domain.eligibility.dto.PolicyEligibilityResponse;
import com.example.benefit.domain.eligibility.service.EligibilityChangeService;
import com.example.benefit.domain.eligibility.service.EligibilityService;
import com.example.benefit.domain.eligibility.service.EligibilitySummaryService;
import com.example.benefit.domain.eligibility.service.JudgedPolicyService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "판정", description = "신청 가능성 판정 결과와 근거")
@RestController
@RequiredArgsConstructor
public class EligibilityController {

    private static final int MAX_PAGE_SIZE = 50;
    /** 끝을 넘은 쪽은 어차피 빈 목록이다. 아주 큰 값이 와도 위치 계산이 int를 넘지 않게 막는다. */
    private static final int MAX_PAGE = 100_000;

    private final EligibilitySummaryService summaryService;
    private final EligibilityService eligibilityService;
    private final EligibilityChangeService changeService;
    private final JudgedPolicyService judgedPolicyService;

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

    /**
     * 판정한 정책 목록 — 맞춤 혜택 카드의 조건 표시와 '조건이 맞지 않는 정책' 목록 (회원, 노션 API 목록에 번호 없음)
     *
     * @param statuses  볼 판정 상태(LIKELY·DUPLICATE_CHECK·NEEDS_INFO·NOTICE_CHECK·PARTIAL·UPCOMING·CLOSED·NOT_ELIGIBLE), 쉼표로 구분(예: PARTIAL,NOT_ELIGIBLE). 비우면 모두
     * @param policyIds 이 정책만, 쉼표로 구분(예: 2051,3107, 최대 100개). 비우면 모두
     * @param page      0부터
     * @param size      한 번에 받을 개수(최대 50)
     */
    @GetMapping("/api/v1/me/eligibility/policies")
    public ApiResponse<JudgedPoliciesResponse> judgedPolicies(@CurrentMemberId Long memberId,
                                                              @RequestParam(required = false) String statuses,
                                                              @RequestParam(required = false) String policyIds,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "20") int size) {
        Page<JudgedPoliciesResponse.Item> items = judgedPolicyService.judgedPolicies(memberId, statuses, policyIds,
                Math.clamp(page, 0, MAX_PAGE), Math.clamp(size, 1, MAX_PAGE_SIZE));
        return ApiResponse.of(new JudgedPoliciesResponse(items.getContent()),
                PageMeta.of(items.getNumber(), items.getSize(), items.getTotalElements()));
    }

    /** 판정 변경 이력 — 마이페이지 '최근 판정이 바뀐 정책' (회원, 노션 API 목록에 번호 없음) */
    @GetMapping("/api/v1/me/eligibility/changes")
    public ApiResponse<EligibilityChangesResponse> changes(@CurrentMemberId Long memberId) {
        return ApiResponse.of(changeService.recentChanges(memberId));
    }
}
