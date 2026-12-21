package com.example.benefit.inquiry;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 회원 탈퇴 시 1:1 문의를 지운다 (API-026).
 */
@Component
public class InquiryWithdrawalListener {

    private final InquiryRepository repository;

    public InquiryWithdrawalListener(InquiryRepository repository) {
        this.repository = repository;
    }

    @EventListener
    public void on(MemberWithdrawnEvent event) {
        repository.deleteAllByMemberId(event.memberId());
    }
}
