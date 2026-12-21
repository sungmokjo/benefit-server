package com.example.benefit.received.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

/**
 * API-065 수령 혜택 추가 요청 (MY-02).
 * policyId는 선택(정책과 연결 없이 직접 추가 가능). 금액은 원 단위 정수.
 */
public record ReceivedBenefitCreateRequest(
        Long policyId,
        String policyName,
        @NotNull @PositiveOrZero Long amount,
        LocalDate receivedAt,
        String memo
) {
}
