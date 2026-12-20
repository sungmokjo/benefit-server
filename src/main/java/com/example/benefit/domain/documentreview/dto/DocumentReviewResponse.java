package com.example.benefit.domain.documentreview.dto;

import com.example.benefit.domain.documentreview.entity.DocumentReviewResult;
import com.example.benefit.domain.documentreview.entity.ReviewCheck;
import com.example.benefit.domain.documentreview.entity.ReviewStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-046 검토 결과(검토 목록의 한 건도 같은 모양). 처리 중이면 documentType·result는 null, findings는 빈 목록.
 *
 * @param fileName   올린 파일 이름(경로를 떼고 고유식별정보를 가린 값). 없으면 null
 * @param uploadedAt 올린 시각
 */
public record DocumentReviewResponse(
        Long reviewId,
        Long policyId,
        String fileName,
        ReviewStatus status,
        DocumentType documentType,
        DocumentReviewResult result,
        List<Finding> findings,
        boolean masked,
        OffsetDateTime uploadedAt,
        OffsetDateTime expiresAt
) {

    public record DocumentType(Long documentId, String name, BigDecimal confidence) {
    }

    public record Finding(ReviewCheck check, DocumentReviewResult result, String message) {
    }
}
