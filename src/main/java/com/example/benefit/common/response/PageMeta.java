package com.example.benefit.common.response;

/**
 * 목록 응답 메타 (명세 1장: page 0부터, size 기본 20 최대 50).
 */
public record PageMeta(int page, int size, long totalElements, int totalPages) {

    public static PageMeta of(int page, int size, long totalElements) {
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PageMeta(page, size, totalElements, totalPages);
    }
}
