package com.example.benefit.domain.aiexplanation.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** 요약 문장의 근거 원문 구간. */
public record CitedSpan(
        @JsonPropertyDescription("근거가 되는 요약 줄 번호(1~3)") int line,
        @JsonPropertyDescription("원문 필드 키(target, selectionCriteria, supportContent, amountText, supportPeriod, applyPeriod 중 하나)") String field,
        @JsonPropertyDescription("원문에서 그대로 복사한 구간") String text
) {
}
