package com.example.benefit.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;

/**
 * 신청 기간 (명세 6장).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplyPeriod(
        OffsetDateTime start,
        OffsetDateTime end,
        boolean alwaysOpen,
        String text
) {
}
