package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.HomeResponse;
import com.example.benefit.benefit.dto.HomeResponse.Section;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 홈 큐레이션 서비스 (BEN-01, 비로그인). 대상별 정책은 홈이 API-116으로 따로 부른다.
 */
@Service
public class HomeService {

    static final int CLOSING_SIZE = 10;

    private final PolicyService policyService;

    public HomeService(PolicyService policyService) {
        this.policyService = policyService;
    }

    /** API-115: 비로그인 홈 큐레이션 섹션. */
    public HomeResponse getHome() {
        return new HomeResponse(List.of(
                new Section("CLOSING_SOON", "이번 주에 마감돼요", policyService.closingSoon(CLOSING_SIZE))));
    }
}
