package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository.DuplicateRow;
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 같은 정책({@link PolicyDuplicates})의 대표를 policies.duplicate_of에 적는다. 정책은 지우지 않으므로, 묶는 기준을 고치면 다음에 돌 때 풀리거나 다시 묶인다.
 * 원천의 내용이 바뀐 것이 아니라 updated_at은 그대로 둔다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PolicyDuplicateMarker {

    private final PolicyRepository policyRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @EventListener(ApplicationReadyEvent.class)
    void onStartup() {
        markSafely();
    }

    @EventListener
    void onCollected(PoliciesCollectedEvent event) {
        markSafely();
    }

    /** 마감이 지나거나 모집이 시작되면 대표가 바뀔 수 있다. */
    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Seoul")
    void onNewDay() {
        markSafely();
    }

    /** 실패해도 수집이나 서버 시작을 막지 않는다. 전에 적은 대표를 그대로 쓴다. */
    private void markSafely() {
        try {
            log.info("Policy duplicates marked: {} changed", mark());
        } catch (RuntimeException e) {
            log.error("Could not mark the duplicate policies", e);
        }
    }

    /** @return 대표가 달라져 고친 정책 수 */
    public synchronized int mark() {
        List<DuplicateRow> rows = policyRepository.findDuplicateRows();
        Map<Long, Long> duplicates = PolicyDuplicates.find(rows.stream().map(DuplicateRow::policy).toList(), LocalDateTime.now(clock));
        List<Object[]> changes = rows.stream()
                .filter(row -> !Objects.equals(row.duplicateOf(), duplicates.get(row.policy().id())))
                .map(row -> new Object[] {duplicates.get(row.policy().id()), row.policy().id()})
                .toList();
        if (!changes.isEmpty()) {
            jdbcTemplate.batchUpdate("UPDATE policies SET duplicate_of = ?, updated_at = updated_at WHERE id = ?", changes,
                    new int[] {Types.BIGINT, Types.BIGINT});
            eventPublisher.publishEvent(new PolicyDuplicatesChangedEvent());
        }
        return changes.size();
    }
}
