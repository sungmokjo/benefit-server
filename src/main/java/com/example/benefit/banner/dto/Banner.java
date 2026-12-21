package com.example.benefit.banner.dto;

/**
 * API-122 배너. linkUrl은 없으면 null(누를 수 없는 배너).
 */
public record Banner(
        Long bannerId,
        String title,
        String imageUrl,
        String linkUrl
) {
}
