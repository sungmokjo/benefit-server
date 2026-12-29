package com.example.benefit.benefit;

import com.example.benefit.domain.collection.service.PoliciesCollectedEvent;
import com.example.benefit.domain.collection.service.PolicyDuplicatesChangedEvent;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository.SearchRow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * 정책 검색용 목록을 메모리에 들고 있는다(API-036, API-116). 정책 2만 건을 원문까지 부를 때마다 읽으면 한 번에 0.3~1초가 걸리고,
 * 홈은 분야마다 하나씩 여덟 번쯤 부른다.
 * <ul>
 *   <li>서버가 요청을 받기 전에 읽어 두고, 수집이 끝나면 바로 다시 읽는다. 정책을 쓰는 곳은 수집뿐이다.</li>
 *   <li>그 밖의 변경(수집 중인 정책, DB를 직접 고친 것)은 {@code benefit.policy-search.max-age}가 지난 뒤 첫 검색이 뒤에서 다시 읽게 한다.
 *       그동안은 전에 읽은 목록으로 답해, 아무도 기다리지 않는다.</li>
 *   <li>다시 읽지 못하면 전에 읽은 목록을 계속 쓴다.</li>
 * </ul>
 */
@Slf4j
@Component
class PolicySearchIndex implements SmartInitializingSingleton {

    /** 최신 등록순. 기본 정렬이라 미리 해 두면 검색할 때 다시 섞을 것이 없다. */
    static final Comparator<SearchablePolicy> LATEST = Comparator
            .comparing(SearchablePolicy::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(SearchablePolicy::id, Comparator.reverseOrder());

    private final PolicyRepository policyRepository;
    private final TaskExecutor executor;
    private final Clock clock;
    private final Duration maxAge;
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private volatile Loaded loaded;

    PolicySearchIndex(PolicyRepository policyRepository, @Qualifier("applicationTaskExecutor") TaskExecutor executor,
                      Clock clock, @Value("${benefit.policy-search.max-age}") Duration maxAge) {
        this.policyRepository = policyRepository;
        this.executor = executor;
        this.clock = clock;
        this.maxAge = maxAge;
    }

    /** 목록에 보일 정책(최신 등록순). 같은 정책은 대표만 있다. 고치지 않는다. */
    List<SearchablePolicy> policies() {
        if (maxAge.isZero()) {
            return read();
        }
        Loaded current = loaded;
        if (current == null) {
            // 서버를 켤 때 읽지 못한 경우. 이 요청은 직접 읽어 답하고, 다음 요청이 쓸 것은 뒤에서 읽는다
            refreshInBackground();
            return read();
        }
        if (!clock.instant().isBefore(current.at().plus(maxAge))) {
            refreshInBackground();
        }
        return current.policies();
    }

    /** 웹 서버가 요청을 받기 전에 불린다. */
    @Override
    public void afterSingletonsInstantiated() {
        if (!maxAge.isZero()) {
            refresh();
        }
    }

    @EventListener
    void onCollected(PoliciesCollectedEvent event) {
        if (!maxAge.isZero()) {
            refresh();
        }
    }

    @EventListener
    void onDuplicatesChanged(PolicyDuplicatesChangedEvent event) {
        if (!maxAge.isZero()) {
            refresh();
        }
    }

    private void refreshInBackground() {
        if (!refreshing.compareAndSet(false, true)) {
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    refresh();
                } finally {
                    refreshing.set(false);
                }
            });
        } catch (RuntimeException e) { // 서버가 꺼지는 중이면 받지 않는다
            refreshing.set(false);
        }
    }

    /** 겹치면 한 번에 하나씩 읽는다. 나중에 시작한 것이 나중에 끝나, 수집 전에 읽은 목록이 수집 뒤의 목록을 덮지 않는다. */
    private synchronized void refresh() {
        try {
            Instant startedAt = clock.instant();
            loaded = new Loaded(read(), startedAt);
        } catch (RuntimeException e) {
            log.error("Could not read the policies for searching; keeping the previous list", e);
        }
    }

    private List<SearchablePolicy> read() {
        List<SearchRow> rows = policyRepository.findSearchRows();
        Map<Long, List<String>> hiddenNames = rows.stream().filter(row -> row.duplicateOf() != null)
                .collect(Collectors.groupingBy(SearchRow::duplicateOf, Collectors.mapping(SearchRow::name, Collectors.toList())));
        return rows.stream().filter(row -> row.duplicateOf() == null)
                .map(row -> SearchablePolicy.of(row, hiddenNames.getOrDefault(row.id(), List.of())))
                .sorted(LATEST).toList();
    }

    private record Loaded(List<SearchablePolicy> policies, Instant at) {
    }
}
