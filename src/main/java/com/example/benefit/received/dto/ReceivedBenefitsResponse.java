package com.example.benefit.received.dto;

import java.util.List;

/**
 * API-064 수령 혜택 목록·누적액 응답 (MY-02).
 * {@code totalAmount}는 수령액 합계(원). 금액을 적지 않은 것은 더하지 않는다.
 */
public record ReceivedBenefitsResponse(
        long totalAmount,
        List<ReceivedBenefit> items
) {
}
