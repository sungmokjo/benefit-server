package com.example.benefit.code.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * API-014 지역 코드 (시도 → 시군구 트리).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RegionCode(
        String code,
        String name,
        List<RegionCode> children
) {
}
