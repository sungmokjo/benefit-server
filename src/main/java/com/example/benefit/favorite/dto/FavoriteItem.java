package com.example.benefit.favorite.dto;

import com.example.benefit.common.dto.PolicyCard;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import java.time.OffsetDateTime;

/**
 * API-048 관심 정책 항목: PolicyCard 필드 + 아래 필드(같은 단계로 펼쳐서 준다).
 * available: 정책이 원천에서 사라졌으면 false — '현재 제공되지 않는 정책'으로 보여 준다(이때 카드는 policyId·name만 있음).
 * outOfRegion: 거주 지역 변경으로 '대상 지역 아님'이면 true.
 */
public record FavoriteItem(
        @JsonUnwrapped PolicyCard card,
        OffsetDateTime savedAt,
        boolean outOfRegion,
        boolean available
) {
}
