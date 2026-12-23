package com.example.benefit.domain.documentreview.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** 업로드가 커밋된 뒤 별도 스레드에서 검토한다(202 응답 후 처리). */
@Component
@RequiredArgsConstructor
class DocumentReviewSubmittedListener {

    private final DocumentReviewProcessor processor;

    @Async("documentReviewExecutor")
    @TransactionalEventListener
    void onSubmitted(DocumentReviewSubmittedEvent event) {
        processor.process(event.reviewId(), event.content(), event.fileType());
    }
}
