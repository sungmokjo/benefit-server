package com.example.benefit.domain.eligibility.service;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.onboarding.OnboardingStore;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class EligibilityRefreshSchedulerTest {

    private final PolicyMatchRepository matchRepository = mock(PolicyMatchRepository.class);
    private final EligibilityJobService jobService = mock(EligibilityJobService.class);
    private final EligibilityChangeService changeService = mock(EligibilityChangeService.class);
    private final OnboardingStore onboardingStore = mock(OnboardingStore.class);
    private final EligibilityRefreshScheduler scheduler =
            new EligibilityRefreshScheduler(matchRepository, jobService, changeService, onboardingStore);

    /** 마감·모집 시작뿐 아니라, '모름'으로 답한 질문을 30일 뒤에 다시 묻는 것과 배포로 바뀐 판정 기준도 이 작업이 반영한다. */
    @Test
    void 판정_결과가_있는_회원을_모두_다시_판정하고_한_회원이_실패해도_이어서_한다() {
        given(matchRepository.findMemberIds()).willReturn(List.of(1L, 2L, 3L));
        given(jobService.start(2L, "DAILY_REFRESH")).willThrow(new IllegalStateException("판정 작업을 만들지 못함"));

        scheduler.refreshDaily();

        verify(jobService).start(1L, "DAILY_REFRESH");
        verify(jobService).start(3L, "DAILY_REFRESH");
        verify(changeService).purgeExpired();
    }

    /** 나중에 지우면 지난 답으로 하루를 더 판정한다. */
    @Test
    void 오래된_임신과_출산_답을_지운_다음에_판정한다() {
        given(matchRepository.findMemberIds()).willReturn(List.of(1L));

        scheduler.refreshDaily();

        InOrder order = inOrder(onboardingStore, jobService);
        order.verify(onboardingStore).removeExpired(1L);
        order.verify(jobService).start(1L, "DAILY_REFRESH");
    }
}
