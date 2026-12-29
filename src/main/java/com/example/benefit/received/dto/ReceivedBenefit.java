package com.example.benefit.received.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 실제 수령 혜택 (MY-02). 금액은 원 단위 정수(명세 1장)이고, 적지 않았으면 빠진다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReceivedBenefit(
        Long receivedId,
        Long policyId,
        String policyName,
        Long amount,
        LocalDate receivedAt,
        String memo,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
