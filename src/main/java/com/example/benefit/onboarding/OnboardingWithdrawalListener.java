package com.example.benefit.onboarding;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴 시 상황 입력(온보딩) 응답·진행 상태 삭제 (API-026). 소득 등 민감정보가 남지 않게 한다.
 */
@Component
public class OnboardingWithdrawalListener {

    private final OnboardingStore store;

    public OnboardingWithdrawalListener(OnboardingStore store) {
        this.store = store;
    }

    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        store.deleteAll(event.memberId());
    }
}
