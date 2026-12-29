package com.example.benefit.benefit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.service.PoliciesCollectedEvent;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository.SearchRow;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 검색용 정책 목록을 언제 다시 읽는지. */
class PolicySearchIndexTest {

    private static final Duration MAX_AGE = Duration.ofMinutes(5);

    private final PolicyRepository policyRepository = mock(PolicyRepository.class);
    private final Clock clock = mock(Clock.class);
    /** 뒤에서 돌 작업. 테스트가 직접 돌린다. */
    private final Queue<Runnable> background = new ArrayDeque<>();
    private final PolicySearchIndex index = index(MAX_AGE);

    private PolicySearchIndex index(Duration maxAge) {
        return new PolicySearchIndex(policyRepository, background::add, clock, maxAge);
    }

    @BeforeEach
    void setUp() {
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
        at(Duration.ZERO);
        when(policyRepository.findSearchRows()).thenReturn(List.of(row(1L)), List.of(row(1L), row(2L)));
    }

    @Test
    void reads_policies_once_for_many_searches() {
        index.afterSingletonsInstantiated();

        assertThat(ids(index)).containsExactly(1L);
        assertThat(ids(index)).containsExactly(1L);
        verify(policyRepository, times(1)).findSearchRows();
        assertThat(background).isEmpty();
    }

    @Test
    void answers_with_the_old_list_while_reading_the_new_one_in_the_background() {
        index.afterSingletonsInstantiated();
        at(MAX_AGE);

        assertThat(ids(index)).containsExactly(1L); // 기다리지 않는다
        assertThat(ids(index)).containsExactly(1L);
        assertThat(background).hasSize(1); // 여럿이 불러도 한 번만 읽는다

        background.remove().run();
        assertThat(ids(index)).containsExactly(2L, 1L);
        assertThat(background).isEmpty();

        at(MAX_AGE.multipliedBy(2)); // 다음에도 다시 읽는다
        index.policies();
        assertThat(background).hasSize(1);
    }

    @Test
    void reads_again_as_soon_as_a_collection_ends() {
        index.afterSingletonsInstantiated();

        index.onCollected(new PoliciesCollectedEvent(CollectionSource.GOV24));

        assertThat(ids(index)).containsExactly(2L, 1L);
    }

    @Test
    void keeps_the_old_list_when_reading_fails() {
        index.afterSingletonsInstantiated();
        when(policyRepository.findSearchRows()).thenThrow(new IllegalStateException("DB down"))
                .thenReturn(List.of(row(3L)));

        index.onCollected(new PoliciesCollectedEvent(CollectionSource.GOV24)); // 수집을 실패로 만들지 않는다
        assertThat(ids(index)).containsExactly(1L);

        at(MAX_AGE);
        index.policies();
        background.remove().run();
        assertThat(ids(index)).containsExactly(3L);
    }

    @Test
    void still_answers_when_the_first_read_failed_at_startup() {
        when(policyRepository.findSearchRows()).thenThrow(new IllegalStateException("DB down"))
                .thenReturn(List.of(row(1L)));

        index.afterSingletonsInstantiated(); // 서버는 켜진다

        assertThat(ids(index)).containsExactly(1L);
        background.remove().run();
        assertThat(ids(index)).containsExactly(1L);
        verify(policyRepository, times(3)).findSearchRows();
    }

    @Test
    void reads_every_time_when_max_age_is_zero() {
        PolicySearchIndex noCache = index(Duration.ZERO);
        noCache.afterSingletonsInstantiated();

        assertThat(ids(noCache)).containsExactly(1L);
        assertThat(ids(noCache)).containsExactly(2L, 1L);
        assertThat(background).isEmpty();
    }

    private void at(Duration elapsed) {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-28T00:00:00Z").plus(elapsed));
    }

    private static List<Long> ids(PolicySearchIndex index) {
        return index.policies().stream().map(SearchablePolicy::id).toList();
    }

    private static SearchRow row(long id) {
        return new SearchRow(id, "정책 " + id, null, null, null, null, null, null, true,
                LocalDateTime.of(2026, 1, 1, 0, 0), null, null, null);
    }
}
