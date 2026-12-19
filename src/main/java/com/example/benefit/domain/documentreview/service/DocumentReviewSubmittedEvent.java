package com.example.benefit.domain.documentreview.service;

/** 원본은 이 이벤트로 메모리에서만 전달되고 어디에도 저장하지 않는다. */
record DocumentReviewSubmittedEvent(Long reviewId, byte[] content, DocumentFileType fileType) {
}
