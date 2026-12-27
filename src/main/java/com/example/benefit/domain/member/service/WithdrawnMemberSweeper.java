package com.example.benefit.domain.member.service;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.domain.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 탈퇴와 겹친 요청이 남긴 회원 데이터를 지운다(API-026).
 *
 * <p>토큰을 확인한 뒤 저장하기 전에 탈퇴가 끝나면, 탈퇴가 이미 데이터를 지운 뒤에 저장돼 지울 기회가 없다.
 * 저장하는 곳이 많아 하나씩 막지 않고, 회원의 요청이 끝날 때마다 회원이 아직 있는지 보고 없으면 탈퇴 정리를 다시 한다.
 * 탈퇴 요청 자신도 끝나면 한 번 더 지우므로, 탈퇴가 커밋되기 직전에 저장된 것도 지워진다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WithdrawnMemberSweeper {

    private static final int ATTEMPTS = 5;

    private final MemberRepository memberRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    /** 요청을 시작할 때 있던 회원이 지금 없으면 남은 데이터를 지운다. 이미 나간 응답을 바꾸지 않게 예외는 던지지 않는다. */
    public void sweepIfWithdrawn(Long memberId) {
        try {
            if (!memberRepository.existsById(memberId)) {
                sweep(memberId);
            }
        } catch (RuntimeException e) {
            log.error("Could not sweep the data of a withdrawn member memberId={}", memberId, e);
        }
    }

    /**
     * 겹친 요청이 여럿이면 저마다 같은 행을 지우려다 한쪽이 되돌려질 수 있어 다시 한다. 이때 나는 오류는 정리하는 곳마다
     * 종류가 달라(JPA의 OptimisticLockException은 스프링 예외로 바뀌지 않는다) 가리지 않는다.
     */
    private void sweep(Long memberId) {
        for (int attempt = 1; ; attempt++) {
            try {
                transactionTemplate.executeWithoutResult(
                        status -> eventPublisher.publishEvent(new MemberWithdrawnEvent(memberId)));
                return;
            } catch (RuntimeException e) {
                if (attempt == ATTEMPTS) {
                    throw e;
                }
            }
        }
    }
}
