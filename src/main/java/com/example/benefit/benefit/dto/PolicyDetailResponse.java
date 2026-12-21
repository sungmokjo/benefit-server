package com.example.benefit.benefit.dto;

import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.dto.Reason;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * API-035 정책 상세 응답 (BEN-02).
 * 판정 근거가 포함되므로 disclaimer를 함께 준다(명세 1장 ELG-02).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PolicyDetailResponse(
        PolicyCard card,
        String description,
        List<Reason> reasons,
        String applyUrl,
        String disclaimer
) {
}
