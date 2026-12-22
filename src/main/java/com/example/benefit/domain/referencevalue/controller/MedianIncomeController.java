package com.example.benefit.domain.referencevalue.controller;

import com.example.benefit.domain.referencevalue.dto.MedianIncomeTableResponse;
import com.example.benefit.domain.referencevalue.service.MedianIncomeService;
import com.example.benefit.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "소득", description = "소득 비율 계산, 기준중위소득 표, 정책별 소득 기준 대조")
@RestController
@RequiredArgsConstructor
public class MedianIncomeController {

    private final MedianIncomeService medianIncomeService;

    /**
     * API-032 기준중위소득 표 (공개)
     *
     * @param years 볼 연도, 쉼표로 구분(예: 2026,2027, 최대 10개). 없으면 적용 중인 연도와 고시된 다음 연도
     */
    @GetMapping("/api/v1/reference-values/median-income")
    public ApiResponse<MedianIncomeTableResponse> getMedianIncomeTable(@RequestParam(required = false) String years) {
        return ApiResponse.of(medianIncomeService.table(YearsParameter.parse(years)));
    }
}
