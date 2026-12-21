package com.example.benefit.banner;

import com.example.benefit.banner.dto.Banner;
import com.example.benefit.common.response.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 배너 API (S05 홈, 공개) / 담당: 이다원.
 * API-122 GET /api/v1/banners.
 */
@RestController
@RequestMapping("/api/v1/banners")
public class BannerController {

    private final BannerService bannerService;

    public BannerController(BannerService bannerService) {
        this.bannerService = bannerService;
    }

    /** API-122: 노출 중인 배너(노출 순서대로). */
    @GetMapping
    public ApiResponse<List<Banner>> list() {
        return ApiResponse.of(bannerService.visibleBanners());
    }
}
