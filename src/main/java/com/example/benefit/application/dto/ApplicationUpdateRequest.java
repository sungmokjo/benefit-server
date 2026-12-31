package com.example.benefit.application.dto;

import com.example.benefit.common.enums.ApplicationStatus;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * API-062 신청 상태 변경 요청 (MY-01). 보낸 필드만 수정.
 */
public record ApplicationUpdateRequest(
        ApplicationStatus status,
        LocalDate appliedAt,
        @Size(max = 1000) String memo
) {
}
