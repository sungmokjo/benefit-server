package com.example.benefit.received.dto;

import jakarta.validation.constraints.PositiveOrZero;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * API-066 수령 혜택 수정 요청 (MY-02). 보낸 필드만 수정.
 */
public record ReceivedBenefitUpdateRequest(
        @PositiveOrZero Long amount,
        LocalDate receivedAt,
        @Size(max = 1000) String memo
) {
}
