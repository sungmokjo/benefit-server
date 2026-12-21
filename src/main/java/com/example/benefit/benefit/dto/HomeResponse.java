package com.example.benefit.benefit.dto;

import com.example.benefit.common.dto.PolicyCard;

import java.util.List;

/**
 * API-115 홈 큐레이션(비로그인) 응답 (BEN-01).
 */
public record HomeResponse(List<Section> sections) {

    public record Section(
            String key,
            String title,
            List<PolicyCard> policies
    ) {
    }
}
