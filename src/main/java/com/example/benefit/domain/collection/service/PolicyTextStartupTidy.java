package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.repository.CollectedPolicyWriter;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter.TidiedChunk;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 서버가 켜질 때 저장된 정책의 글을 지금 규칙({@link PolicyTexts})으로 다시 다듬는다. 정부24는 매일 바뀐 정책만 읽어서, 규칙이 없을 때
 * 저장한 깨진 글자가 원천이 정책을 고칠 때까지 남기 때문이다. 이미 다듬은 글은 건드리지 않는다.
 * 모든 정책을 읽느라 몇 초 걸려 서버가 요청을 받는 것을 막지 않게 따로 돌린다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "benefit.collection.tidy-on-startup.enabled", havingValue = "true", matchIfMissing = true)
class PolicyTextStartupTidy {

    private final CollectedPolicyWriter policyWriter;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        try {
            int tidied = 0;
            Optional<TidiedChunk> chunk = policyWriter.tidyAfter(0);
            while (chunk.isPresent()) {
                tidied += chunk.get().tidied();
                chunk = policyWriter.tidyAfter(chunk.get().lastPolicyId());
            }
            log.info("Policy texts tidied on startup: {}", tidied);
        } catch (RuntimeException e) {
            // 정책마다 커밋하므로 고친 데까지는 남고, 다음에 켤 때 나머지를 고친다
            log.error("Could not tidy the stored policy texts on startup", e);
        }
    }
}
