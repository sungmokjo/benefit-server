package com.example.benefit.dashboard;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.dashboard.dto.DashboardResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 마이페이지 요약 API — MY-01 / 담당: 박정혁.
 * API-059 GET /api/v1/me/dashboard.
 */
@RestController
@RequestMapping("/api/v1/me/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /** API-059: 마이페이지 요약(관심·서류·신청 집계). */
    @GetMapping
    public ApiResponse<DashboardResponse> getDashboard() {
        return ApiResponse.of(dashboardService.getDashboard(CurrentMember.id()));
    }
}
