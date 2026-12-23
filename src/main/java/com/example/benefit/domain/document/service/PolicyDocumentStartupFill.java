package com.example.benefit.domain.document.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 서버가 켜질 때 정책 서류 목록을 채운다. 자동 채우기가 생기기 전에 수집한 정책은 원문이 바뀌기 전까지 목록이 비어 있고,
 * 나누는 규칙은 배포로 바뀌기 때문이다. 이미 맞는 목록과 운영자가 저장한 목록은 건드리지 않는다.
 * 정책이 많으면 수십 초 걸려 서버가 요청을 받는 것을 막지 않게 따로 돌린다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "benefit.document.fill-on-startup.enabled", havingValue = "true", matchIfMissing = true)
class PolicyDocumentStartupFill {

    static final String ACTOR = "SYSTEM_STARTUP";

    private final PolicyDocumentAdminService policyDocumentAdminService;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        try {
            policyDocumentAdminService.fillDocuments(ACTOR);
        } catch (RuntimeException e) {
            // 묶음마다 커밋하므로 채운 데까지는 남고, 다음에 켤 때 이어서 채운다
            log.error("Could not fill the policy document lists on startup", e);
        }
    }
}
