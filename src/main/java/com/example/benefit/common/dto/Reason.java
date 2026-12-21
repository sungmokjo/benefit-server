package com.example.benefit.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 조건별 판정 근거 (명세 6장 ELG-01·02).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Reason(
        String conditionName,
        String conditionType,
        String result,
        String unknownReason,
        String myValueSummary,
        String criterionText,
        String sentence,
        String sourceExcerpt,
        String sourceUrl
) {
}
