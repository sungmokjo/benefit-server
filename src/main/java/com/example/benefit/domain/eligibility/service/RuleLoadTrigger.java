package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.collection.service.PoliciesCollectedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 규칙 파일을 반영할 때: 배포로 파일이 바뀌는 서버 시작, 규칙을 붙일 정책이나 원문이 바뀌는 수집 끝. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "benefit.eligibility.rules.enabled", havingValue = "true", matchIfMissing = true)
class RuleLoadTrigger {

    private final RuleLoader ruleLoader;

    /** 끊긴 판정 작업이 다시 돌기 전에({@link EligibilityJobRecovery}) 새 규칙을 넣는다. */
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @EventListener(ApplicationReadyEvent.class)
    void onStartup() {
        ruleLoader.load();
    }

    @EventListener
    void onCollected(PoliciesCollectedEvent event) {
        ruleLoader.load();
    }
}
