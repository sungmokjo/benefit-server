package com.example.benefit.domain.documentreview.dto;

import com.example.benefit.domain.documentreview.entity.DocumentReviewResult;
import com.example.benefit.domain.documentreview.entity.ReviewCheck;
import com.example.benefit.domain.documentreview.entity.ReviewStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-046 검토 결과(검토 목록의 한 건도 같은 모양). 처리 중이면 documentType은 null, findings는 빈 목록.
 * 검토가 끝났어도 종류를 알아보지 못했으면 documentType은 null이다.
 *
 * @param fileName   올린 파일 이름(경로를 떼고 고유식별정보를 가린 값). 없으면 null
 * @param result     화면의 결과: NO_ISSUE_FOUND(형식상 이상 없음) / NEEDS_CHECK(확인 필요). 처리 중이거나
 *                   다시 찍기·유형 선택이 필요하거나, 종류만 알아내고 검사한 것이 없어도 확인 필요다
 * @param note       확인할 점 한 줄(결과와 같은 등급의 검사 문장, 처리 중·다시 찍기·유형 선택 안내)
 * @param masked     올린 원본을 지웠는지. 가린 글만 남았거나 남긴 글이 없으면 true, 처리 중이면 false
 * @param uploadedAt 올린 시각
 */
public record DocumentReviewResponse(
        Long reviewId,
        Long policyId,
        String fileName,
        ReviewStatus status,
        DocumentType documentType,
        DocumentReviewResult result,
        String note,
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
