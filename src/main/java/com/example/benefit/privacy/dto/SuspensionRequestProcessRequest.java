package com.example.benefit.privacy.dto;

import com.example.benefit.privacy.SuspensionRequestStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 운영자: 처리 결과. status는 COMPLETED 또는 REJECTED, resultMessage는 회원에게 보여줄 안내.
 */
public record SuspensionRequestProcessRequest(
        @NotNull SuspensionRequestStatus status,
        @NotBlank @Size(max = 1000) String resultMessage
) {
}
