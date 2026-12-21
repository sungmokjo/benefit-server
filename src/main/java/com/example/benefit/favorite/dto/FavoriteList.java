package com.example.benefit.favorite.dto;

import java.util.List;

/** API-048 관심 정책 목록. 페이지 정보는 meta로 준다. */
public record FavoriteList(List<FavoriteItem> items) {
}
