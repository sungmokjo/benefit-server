package com.example.benefit.common.dto;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.PolicyType;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 정책 카드 — 목록 API 공통 (명세 6장).
 * 비로그인이면 {@code status}는 null.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PolicyCard(
        Long policyId,
        String name,
        PolicyType policyType,
        Category category,
        String organization,
        String amountText,
        String supportPeriodText,
        ApplyPeriod applyPeriod,
        Integer dDay,
        boolean deadlineSoon,
        MatchStatus status,
        String statusLabel,
        String primaryReason,
        boolean isFavorite,
        boolean contentChanged,
        SourceInfo source,
        ReapplyGuide reapplyGuide
) {
}
