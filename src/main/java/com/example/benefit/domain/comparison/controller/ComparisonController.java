package com.example.benefit.domain.comparison.controller;

import com.example.benefit.domain.comparison.dto.ComparisonResponse;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse;
import com.example.benefit.domain.comparison.service.ComparisonService;
import com.example.benefit.domain.comparison.service.DuplicateAnalysisService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관심 정책 비교", description = "관심 정책 비교표와 중복 수혜 분석")
@RestController
@RequiredArgsConstructor
public class ComparisonController {

    private final ComparisonService comparisonService;
    private final DuplicateAnalysisService duplicateAnalysisService;

    /**
     * API-057 관심 정책 비교표 (회원, 1~4개)
     *
     * @param policyIds 비교할 관심 정책 ID, 쉼표로 구분(예: 101,102). 1~4개
     */
    @GetMapping("/api/v1/me/comparisons")
    public ApiResponse<ComparisonResponse> compare(@CurrentMemberId Long memberId,
                                                   @RequestParam(required = false) String policyIds) {
        return ApiResponse.of(comparisonService.compare(memberId, policyIds));
    }

    /**
     * API-058 중복 수혜 분석 (회원)
     *
     * @param policyIds 분석할 정책 ID, 쉼표로 구분(최대 20개). 없으면 수령 중·신청 중·관심 정책 전체
     */
    @GetMapping("/api/v1/me/duplicate-analysis")
    public ApiResponse<DuplicateAnalysisResponse> analyze(@CurrentMemberId Long memberId,
                                                          @RequestParam(required = false) String policyIds) {
        return ApiResponse.of(duplicateAnalysisService.analyze(memberId, policyIds));
    }
}
