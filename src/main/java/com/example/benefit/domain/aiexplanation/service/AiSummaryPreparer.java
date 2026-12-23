package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.common.ai.AiDailyQuota;
import com.example.benefit.common.ai.AiProperties;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.domain.aiexplanation.entity.SummaryStatus;
import com.example.benefit.domain.aiexplanation.repository.PolicyAiSummaryRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 정책 설명을 미리 만든다(AI-01). 만들지 못했던 것을 먼저 다시 만들고, 그다음 지금 신청할 수 있는 정책을 마감이 가까운 순으로 만든다.
 * 나머지는 누가 열 때 만든다. 아무도 안 봐도 비용이 들어서 하루에 미리 만드는 수를 따로 제한한다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "benefit.ai.prepare.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
class AiSummaryPreparer {

    private final AiSummaryService summaryService;
    private final PolicyAiSummaryRepository summaryRepository;
    private final StructuredAiClient aiClient;
    private final AiDailyQuota quota;
    private final AiProperties aiProperties;
    private final Clock clock;

    /** 하나씩 차례로 만든다. 설명용 스레드 하나만 써서 화면에서 기다리는 사람 몫을 남긴다. */
    @Async("aiSummaryExecutor")
    @Scheduled(cron = "${benefit.ai.prepare.cron:0 40 * * * *}", zone = "Asia/Seoul")
    void prepare() {
        if (!aiClient.available()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<Long> policyIds = Stream.concat(
                        summaryRepository.findUnfinished(List.of(SummaryStatus.GENERATING, SummaryStatus.LLM_UNAVAILABLE),
                                now.minus(AiSummaryService.RETRY_AFTER)).stream(),
                        summaryRepository.findOpenPolicies(now).stream())
                .distinct()
                .toList();
        for (Long policyId : policyIds) {
            try {
                if (!summaryService.needsSummary(policyId)) {
                    continue;
                }
                if (!quota.tryUse("summary-ahead", aiProperties.dailySummaryPrepareLimit())) {
                    return;
                }
                summaryService.create(policyId);
            } catch (RuntimeException e) {
                log.warn("AI summary for policy {} could not be prepared", policyId, e); // 그사이 지워진 정책 등
            }
        }
    }
}
