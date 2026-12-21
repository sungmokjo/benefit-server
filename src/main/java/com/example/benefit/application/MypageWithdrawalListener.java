package com.example.benefit.application;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.received.ReceivedBenefitRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴 시 마이페이지 데이터 정리 (API-026): 신청 이력(MY-01)·수령 혜택(MY-02).
 */
@Component
public class MypageWithdrawalListener {

    private final ApplicationRepository applicationRepository;
    private final ReceivedBenefitRepository receivedBenefitRepository;

    public MypageWithdrawalListener(ApplicationRepository applicationRepository,
                                    ReceivedBenefitRepository receivedBenefitRepository) {
        this.applicationRepository = applicationRepository;
        this.receivedBenefitRepository = receivedBenefitRepository;
    }

    /** 탈퇴: 회원의 신청 이력·수령 혜택을 모두 지운다. */
    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        applicationRepository.deleteAllByMemberId(event.memberId());
        receivedBenefitRepository.deleteAllByMemberId(event.memberId());
    }
}
