package com.example.benefit.domain.member.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.domain.member.repository.MemberRepository;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class WithdrawnMemberSweeperTest {

    private static final MemberWithdrawnEvent EVENT = new MemberWithdrawnEvent(1L);

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final WithdrawnMemberSweeper sweeper = new WithdrawnMemberSweeper(memberRepository, eventPublisher,
            new TransactionTemplate(mock(PlatformTransactionManager.class)));

    @Test
    void 다른_요청과_같은_행을_지우다_실패하면_다시_지운다() {
        willThrow(new OptimisticLockException()).willDoNothing().given(eventPublisher).publishEvent(EVENT);

        sweeper.sweepIfWithdrawn(1L);

        verify(eventPublisher, times(2)).publishEvent(EVENT);
    }

    @Test
    void 계속_실패해도_요청의_응답은_바꾸지_않는다() {
        willThrow(new IllegalStateException()).given(eventPublisher).publishEvent(EVENT);

        assertThatCode(() -> sweeper.sweepIfWithdrawn(1L)).doesNotThrowAnyException();
    }

    @Test
    void 회원이_있거나_있는지_모르면_아무것도_지우지_않는다() {
        given(memberRepository.existsById(1L)).willReturn(true).willThrow(new IllegalStateException("DB 끊김"));

        sweeper.sweepIfWithdrawn(1L);
        sweeper.sweepIfWithdrawn(1L);

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }
}
