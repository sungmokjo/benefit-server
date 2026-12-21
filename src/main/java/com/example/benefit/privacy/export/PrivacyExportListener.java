package com.example.benefit.privacy.export;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 내보내기 요청이 커밋되면 다른 스레드에서 파일을 만든다. 탈퇴하면 내보내기를 모두 지운다(API-026).
 */
@Component
public class PrivacyExportListener {

    private final PrivacyExportGenerator generator;
    private final PrivacyExportRepository repository;

    public PrivacyExportListener(PrivacyExportGenerator generator, PrivacyExportRepository repository) {
        this.generator = generator;
        this.repository = repository;
    }

    @Async
    @TransactionalEventListener
    public void on(PrivacyExportRequestedEvent event) {
        generator.generate(event.exportId());
    }

    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        repository.deleteAllByMemberId(event.memberId());
    }
}
