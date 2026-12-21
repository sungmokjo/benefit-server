package com.example.benefit.domain.referencevalue.controller;

import com.example.benefit.domain.referencevalue.dto.MedianIncomeTableResponse;
import com.example.benefit.domain.referencevalue.service.MedianIncomeService;
import com.example.benefit.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MedianIncomeController {

    private final MedianIncomeService medianIncomeService;

    /** API-032 기준중위소득 표 (공개) */
    @GetMapping("/api/v1/reference-values/median-income")
    public ApiResponse<MedianIncomeTableResponse> getMedianIncomeTable(@RequestParam(required = false) String years) {
        return ApiResponse.of(medianIncomeService.table(YearsParameter.parse(years)));
    }
}
