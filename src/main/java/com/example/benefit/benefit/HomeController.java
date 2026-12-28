package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.HomeResponse;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.web.BrowserCache;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 홈 큐레이션 API — 혜택 탐색(공개) / 담당: 박정혁.
 * API-115 GET /api/v1/home.
 */
@RestController
@RequestMapping("/api/v1/home")
public class HomeController {

    private final HomeService homeService;

    public HomeController(HomeService homeService) {
        this.homeService = homeService;
    }

    /** API-115: 비로그인 홈 큐레이션. */
    @BrowserCache(seconds = 300)
    @GetMapping
    public ApiResponse<HomeResponse> home() {
        return ApiResponse.of(homeService.getHome());
    }
}
