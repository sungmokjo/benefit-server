package com.example.benefit.benefit.dto;

import com.example.benefit.common.dto.PolicyCard;

import java.util.List;

/**
 * API-037 놓친 혜택·모집 예정 응답 (MIS-01).
 * - missed: 자격은 되나 신청 기간이 지난 정책
 * - upcoming: 신청 시작일이 오늘 이후인 정책
 */
public record MissedBenefitsResponse(
        List<PolicyCard> missed,
        List<PolicyCard> upcoming
) {
}
