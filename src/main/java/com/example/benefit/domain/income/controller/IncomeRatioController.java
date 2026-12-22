package com.example.benefit.domain.income.controller;

import com.example.benefit.domain.income.dto.IncomeRatioRequest;
import com.example.benefit.domain.income.dto.IncomeRatioResponse;
import com.example.benefit.domain.income.service.IncomeRatioService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "소득", description = "소득 비율 계산, 기준중위소득 표, 정책별 소득 기준 대조")
@RestController
@RequiredArgsConstructor
public class IncomeRatioController {

    private final IncomeRatioService incomeRatioService;

    /** API-030 소득 비율 계산 (공개) */
    @PostMapping("/api/v1/income/ratio")
    public ApiResponse<IncomeRatioResponse> calculateRatio(@Valid @RequestBody IncomeRatioRequest request) {
        return ApiResponse.of(incomeRatioService.calculate(request));
    }

    /** API-031 내 소득 비율 (회원) */
    @GetMapping("/api/v1/me/income/ratio")
    public ApiResponse<IncomeRatioResponse> getMyRatio(@CurrentMemberId Long memberId) {
        return ApiResponse.of(incomeRatioService.calculateForMember(memberId));
    }
}
