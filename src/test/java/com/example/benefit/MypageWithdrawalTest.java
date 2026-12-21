package com.example.benefit;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.application.ApplicationRepository;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.received.ReceivedBenefitEntity;
import com.example.benefit.received.ReceivedBenefitRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * API-026 회원 탈퇴 시 마이페이지 데이터 정리(MY-01 신청 이력, MY-02 수령 혜택).
 */
@SpringBootTest
@Transactional
class MypageWithdrawalTest {

    @Autowired ApplicationRepository applicationRepository;
    @Autowired ReceivedBenefitRepository receivedBenefitRepository;
    @Autowired ApplicationEventPublisher eventPublisher;

    @Test
    void withdrawal_clears_applications_and_received_benefits_of_only_that_member() {
        long memberA = 1001L;
        long memberB = 1002L;

        applicationRepository.save(ApplicationEntity.create(
                memberA, 10L, ApplicationStatus.APPLIED, LocalDate.of(2026, 1, 1), "A 신청"));
        receivedBenefitRepository.save(ReceivedBenefitEntity.create(
                memberA, 10L, "정책", 50_000L, LocalDate.of(2026, 1, 2), "A 수령"));
        applicationRepository.save(ApplicationEntity.create(
                memberB, 20L, ApplicationStatus.APPLIED, LocalDate.of(2026, 1, 1), "B 신청"));
        receivedBenefitRepository.save(ReceivedBenefitEntity.create(
                memberB, 20L, "정책", 70_000L, LocalDate.of(2026, 1, 2), "B 수령"));

        eventPublisher.publishEvent(new MemberWithdrawnEvent(memberA));

        assertThat(applicationRepository.countByMemberId(memberA)).isZero();
        assertThat(receivedBenefitRepository.findByMemberIdOrderByReceivedAtDescIdDesc(memberA)).isEmpty();

        assertThat(applicationRepository.countByMemberId(memberB)).isEqualTo(1);
        assertThat(receivedBenefitRepository.findByMemberIdOrderByReceivedAtDescIdDesc(memberB)).hasSize(1);
    }
}
