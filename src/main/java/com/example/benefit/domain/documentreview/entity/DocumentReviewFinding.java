package com.example.benefit.domain.documentreview.entity;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** 검토 결과 한 줄. 순서는 검토 결과의 목록 순서(finding_order)다. */
@Embeddable
public record DocumentReviewFinding(
        @Enumerated(EnumType.STRING) ReviewCheck checkType,
        @Enumerated(EnumType.STRING) DocumentReviewResult reviewResult,
        String message
) {
}
