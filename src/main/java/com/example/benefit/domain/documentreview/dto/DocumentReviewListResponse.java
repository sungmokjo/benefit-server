package com.example.benefit.domain.documentreview.dto;

import java.util.List;

/** 내 검토 목록. 보관 기간이 남은 것만, 최근에 올린 순. */
public record DocumentReviewListResponse(List<DocumentReviewResponse> items) {
}
