package com.example.benefit.application.dto;

import com.example.benefit.common.enums.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * API-061 신청 이력 추가 요청 (MY-01).
 */
public record ApplicationCreateRequest(
        @NotNull Long policyId,
        ApplicationStatus status,
        LocalDate appliedAt,
        String memo
) {
}
