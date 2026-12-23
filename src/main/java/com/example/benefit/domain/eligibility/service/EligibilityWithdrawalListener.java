package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.repository.EligibilityChangeRepository;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 탈퇴하면 판정 변경 이력을 지운다(API-026). 판정 결과·작업은 privacy의 MemberDataPurgeListener가 지운다. */
@Component
@RequiredArgsConstructor
class EligibilityWithdrawalListener {

    private final EligibilityChangeRepository changeRepository;

    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        changeRepository.deleteByMemberId(event.memberId());
    }
}
