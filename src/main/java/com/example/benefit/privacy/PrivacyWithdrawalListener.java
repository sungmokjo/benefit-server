package com.example.benefit.privacy;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 탈퇴 시 처리 정지 요청 기록을 지운다 (API-026).
 */
@Component
public class PrivacyWithdrawalListener {

    private final PrivacySuspensionRequestRepository repository;

    public PrivacyWithdrawalListener(PrivacySuspensionRequestRepository repository) {
        this.repository = repository;
    }

    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        repository.deleteAllByMemberId(event.memberId());
    }
}
