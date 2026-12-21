package com.example.benefit.benefit.dto;

import java.util.List;

/**
 * API-117 정책 필터 코드 응답 (혜택 탐색/검색 화면용).
 */
public record PolicyFiltersResponse(
        List<FilterOption> categories,
        List<FilterOption> policyTypes,
        List<FilterOption> segments
) {

    public record FilterOption(String code, String label) {
    }
}
