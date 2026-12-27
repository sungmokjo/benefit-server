package com.example.benefit.onboarding;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.member.repository.MemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 민감정보 동의를 철회했는데 남아 있는 답을 서버가 켜질 때 지운다. 철회하면서 지우는 {@link SensitiveAnswerWithdrawalHandler}가
 * 없을 때 철회한 회원의 답이 남아 있고, 답은 단계마다 통째로 암호화돼 있어 SQL로는 지울 수 없기 때문이다.
 * 동의한 적이 없는 회원은 건드리지 않는다. 한 번 지우면 다음부터는 지울 것이 없다.
 */
@Component
@ConditionalOnProperty(name = "benefit.consent.purge-on-startup.enabled", havingValue = "true", matchIfMissing = true)
class WithdrawnSensitiveAnswerPurge {

    private static final Logger log = LoggerFactory.getLogger(WithdrawnSensitiveAnswerPurge.class);

    private final ConsentRepository consentRepository;
    private final ConsentService consentService;
    private final MemberRepository memberRepository;
    private final SensitiveAnswerWithdrawalHandler withdrawalHandler;
    private final TransactionTemplate transactionTemplate;

    WithdrawnSensitiveAnswerPurge(ConsentRepository consentRepository, ConsentService consentService,
                                  MemberRepository memberRepository, SensitiveAnswerWithdrawalHandler withdrawalHandler,
                                  TransactionTemplate transactionTemplate) {
        this.consentRepository = consentRepository;
        this.consentService = consentService;
        this.memberRepository = memberRepository;
        this.withdrawalHandler = withdrawalHandler;
        this.transactionTemplate = transactionTemplate;
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        int purged = 0;
        for (Long memberId : consentRepository.findMemberIdsNotAgreed(ConsentType.SENSITIVE)) {
            try {
                if (Boolean.TRUE.equals(transactionTemplate.execute(status -> purge(memberId)))) {
                    purged++;
                }
            } catch (RuntimeException e) {
                // 회원마다 커밋하므로 나머지 회원은 계속 지우고, 이 회원은 다음에 켤 때 다시 해 본다
                log.error("Could not purge the sensitive answers of a member who withdrew consent memberId={}", memberId, e);
            }
        }
        log.info("Members whose sensitive answers were purged on startup: {}", purged);
    }

    /** 지운 답이 있으면 true. */
    private boolean purge(Long memberId) {
        memberRepository.lock(memberId);
        // 목록을 읽은 사이에 다시 동의하고 답했으면 그 답은 두어야 한다
        return !consentService.hasAgreed(memberId, ConsentType.SENSITIVE)
                && !withdrawalHandler.onWithdrawn(memberId, ConsentType.SENSITIVE).purgedFields().isEmpty();
    }
}
