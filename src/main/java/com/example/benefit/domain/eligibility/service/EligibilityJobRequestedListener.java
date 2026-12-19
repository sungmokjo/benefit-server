package com.example.benefit.domain.eligibility.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** 작업이 커밋된 뒤 별도 스레드에서 판정한다(요청은 바로 응답). */
@Slf4j
@Component
@RequiredArgsConstructor
class EligibilityJobRequestedListener {

    private final EligibilityJobRunner runner;

    @Async
    @TransactionalEventListener
    void onRequested(EligibilityJobRequestedEvent event) {
        try {
            runner.run(event.jobId());
        } catch (RuntimeException e) {
            log.error("Eligibility job {} failed", event.jobId(), e);
        }
    }
}
