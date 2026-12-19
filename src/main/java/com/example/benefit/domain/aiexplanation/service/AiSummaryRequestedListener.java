package com.example.benefit.domain.aiexplanation.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** 생성 권한을 잡은 요청이 커밋된 뒤 별도 스레드에서 만든다. 조회 응답은 기다리지 않는다. */
@Slf4j
@Component
@RequiredArgsConstructor
class AiSummaryRequestedListener {

    private final AiSummaryGenerator generator;

    @Async
    @TransactionalEventListener
    void onRequested(AiSummaryRequestedEvent event) {
        try {
            generator.generate(event.policyId(), event.sourceHash());
        } catch (RuntimeException e) {
            log.error("AI summary generation for policy {} failed", event.policyId(), e);
        }
    }
}
