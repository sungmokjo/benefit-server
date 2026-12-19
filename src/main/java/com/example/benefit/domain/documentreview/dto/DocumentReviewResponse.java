package com.example.benefit.domain.documentreview.dto;

import com.example.benefit.domain.documentreview.entity.DocumentReviewResult;
import com.example.benefit.domain.documentreview.entity.ReviewCheck;
import com.example.benefit.domain.documentreview.entity.ReviewStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** API-046 검토 결과. 처리 중이면 documentType·result는 null, findings는 빈 목록. */
public record DocumentReviewResponse(
        Long reviewId,
        ReviewStatus status,
        DocumentType documentType,
        DocumentReviewResult result,
        List<Finding> findings,
        boolean masked,
        OffsetDateTime expiresAt
) {

    public record DocumentType(Long documentId, String name, BigDecimal confidence) {
    }

    public record Finding(ReviewCheck check, DocumentReviewResult result, String message) {
    }
}
