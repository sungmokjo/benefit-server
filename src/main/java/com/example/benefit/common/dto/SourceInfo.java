package com.example.benefit.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 출처·갱신일 (명세 6장 DAT-02).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SourceInfo(
        String source,
        String sourceName,
        LocalDate sourceModifiedAt,
        OffsetDateTime fetchedAt,
        OffsetDateTime verifiedAt
) {
}
