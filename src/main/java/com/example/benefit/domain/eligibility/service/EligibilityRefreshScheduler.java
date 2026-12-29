package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.onboarding.OnboardingStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 판정 결과가 있는 회원을 다시 판정한다(마감·모집 시작, 수집으로 바뀐 정책 반영).
 * 임신·출산처럼 시간이 지나 맞지 않을 답은 판정하기 전에 지워 다시 묻는다.
 * 보관 기간이 지난 판정 변경 이력도 이때 지운다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "benefit.eligibility.refresh.enabled", havingValue = "true", matchIfMissing = true)
class EligibilityRefreshScheduler {

    static final String DAILY_REFRESH = "DAILY_REFRESH";

    private final PolicyMatchRepository matchRepository;
    private final EligibilityJobService jobService;
    private final EligibilityChangeService changeService;
    private final OnboardingStore onboardingStore;

    @Scheduled(cron = "${benefit.eligibility.refresh.cron:0 30 4 * * *}", zone = "Asia/Seoul")
    void refreshDaily() {
        for (Long memberId : matchRepository.findMemberIds()) {
            try {
                onboardingStore.removeExpired(memberId);
                jobService.start(memberId, DAILY_REFRESH);
            } catch (RuntimeException e) {
                log.warn("Daily eligibility refresh for member {} skipped", memberId, e);
            }
        }
        try {
            changeService.purgeExpired();
        } catch (RuntimeException e) {
            log.warn("Purging old eligibility changes failed", e);
        }
    }
}
