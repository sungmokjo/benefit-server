package com.example.benefit.domain.documentreview.dto;

import com.example.benefit.domain.documentreview.entity.ReviewStatus;

/** API-045 응답. */
public record DocumentReviewSubmitResponse(Long reviewId, ReviewStatus status) {
}
