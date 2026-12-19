package com.example.benefit.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 성공 응답 공통 포맷 (명세 3장).
 * 본문은 {@code data}, 목록이면 {@code meta}를 붙인다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(T data, PageMeta meta) {

    public static <T> ApiResponse<T> of(T data) {
        return new ApiResponse<>(data, null);
    }

    public static <T> ApiResponse<T> of(T data, PageMeta meta) {
        return new ApiResponse<>(data, meta);
    }
}
