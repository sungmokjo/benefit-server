package com.example.benefit.domain.member.dto;

import com.example.benefit.domain.member.entity.WithdrawalReason;
import jakarta.validation.constraints.Size;

/**
 * API-026 탈퇴 요청 본문(선택). 본문 없이 보내도 된다.
 * reason: NO_USEFUL_BENEFIT / INACCURATE_RESULT / HARD_TO_USE / TOO_MANY_NOTIFICATIONS /
 *         PRIVACY_CONCERN / ALREADY_RECEIVED / OTHER
 */
public record WithdrawalRequest(
        WithdrawalReason reason,
        @Size(max = 200) String reasonDetail
) {
}
