package com.example.benefit.received.dto;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * API-065 수령 혜택 추가 요청 (MY-02).
 * 정책을 골랐으면 policyId를, 목록에 없는 지원이면 policyName만 보낸다. policyId만 보내면 정책 이름을 채워 저장한다.
 * 금액은 원 단위 정수이고 선택이다.
 */
public record ReceivedBenefitCreateRequest(
        Long policyId,
        @Size(max = 300) String policyName,
        @PositiveOrZero Long amount,
        LocalDate receivedAt,
        @Size(max = 1000) String memo
) {
}
