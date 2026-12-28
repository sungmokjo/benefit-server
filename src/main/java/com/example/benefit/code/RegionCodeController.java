package com.example.benefit.code;

import com.example.benefit.code.dto.RegionCode;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.web.BrowserCache;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 지역 코드 API — 공개 / 담당: 박정혁.
 * API-014 GET /api/v1/codes/regions.
 */
@RestController
@RequestMapping("/api/v1/codes")
public class RegionCodeController {

    private final RegionCodeService regionCodeService;

    public RegionCodeController(RegionCodeService regionCodeService) {
        this.regionCodeService = regionCodeService;
    }

    @BrowserCache(seconds = 300)
    @GetMapping("/regions")
    public ApiResponse<List<RegionCode>> getRegions() {
        return ApiResponse.of(regionCodeService.getRegions());
    }
}
