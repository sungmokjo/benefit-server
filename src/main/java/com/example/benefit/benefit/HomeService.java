package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.HomeResponse;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 홈 큐레이션 서비스 (BEN-01, 비로그인). 현재 스텁.
 */
@Service
public class HomeService {

    /** API-115: 비로그인 홈 큐레이션 섹션. */
    public HomeResponse getHome() {
        // TODO: 추천/인기/마감 임박 등 섹션 구성
        return new HomeResponse(List.of());
    }
}
