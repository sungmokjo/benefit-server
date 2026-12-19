package com.example.benefit.domain.consent.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 동의 이력 한 행. 항목별 가장 최근 행이 현재 상태다. */
public record Consent(
        Long id,
        Long memberId,
        ConsentType consentType,
        LocalDate version,
        boolean agreed,
        LocalDateTime createdAt
) {
}
