package com.example.benefit.domain.applicationguide.service;

import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import com.example.benefit.domain.applicationguide.repository.ApplicationGuideRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 신청 링크 주 1회 헬스체크(APL-01). 허용 도메인이 아닌 링크는 노출하지 않으므로 접속하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "benefit.application-guide.link-health-check", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class ApplyLinkHealthChecker {

    private final ApplicationGuideRepository guideRepository;
    private final OfficialSiteDomainPolicy domainPolicy;
    private final ApplyLinkProbe probe;
    private final Clock clock;

    @Scheduled(cron = "${benefit.application-guide.link-health-check.cron:0 0 4 * * MON}", zone = "Asia/Seoul")
    public void checkAll() {
        int checked = 0;
        int unhealthy = 0;
        for (ApplicationGuide guide : guideRepository.findByApplyUrlIsNotNull()) {
            if (!domainPolicy.isAllowed(guide.getApplyUrl())) {
                continue;
            }
            boolean healthy = probe.isReachable(guide.getApplyUrl());
            guideRepository.updateApplyUrlHealth(guide.getId(), healthy, LocalDateTime.now(clock));
            checked++;
            if (!healthy) {
                unhealthy++;
                log.warn("Apply link unreachable policyId={} url={}", guide.getPolicyId(), guide.getApplyUrl());
            }
        }
        log.info("Apply link health check finished checked={} unhealthy={}", checked, unhealthy);
    }
}
