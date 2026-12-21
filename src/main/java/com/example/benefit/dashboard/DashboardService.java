package com.example.benefit.dashboard;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.dashboard.dto.DashboardResponse;
import org.springframework.stereotype.Service;

/**
 * 마이페이지 요약 서비스 (API-059, MY-01). 현재 스텁.
 */
@Service
public class DashboardService {

    public DashboardResponse getDashboard(Long memberId) {
        // TODO: 관심(NTF-01)·서류(DOC-01)·신청(MY-01) 집계 연동
        return new DashboardResponse(
                Segment.DEFAULT,
                Segment.DEFAULT.label(),
                OnboardingStatus.NOT_STARTED,
                0,
                0,
                0,
                new DashboardResponse.ApplicationSummary(0, 0, 0, 0));
    }
}
