package com.example.benefit.application.dto;

import com.example.benefit.common.enums.ApplicationStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 신청 이력 응답 (MY-01). 목록 항목·단건 공통.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplicationResponse(
        Long applicationId,
        Long policyId,
        String policyName,
        ApplicationStatus status,
        String statusLabel,
        LocalDate appliedAt,
        String memo,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
