package com.example.benefit.domain.documentreview.entity;

import org.springframework.data.relational.core.mapping.Table;

@Table("document_review_findings")
public record DocumentReviewFinding(ReviewCheck checkType, DocumentReviewResult reviewResult, String message) {
}
