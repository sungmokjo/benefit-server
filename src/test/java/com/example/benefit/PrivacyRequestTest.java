package com.example.benefit;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.member.dto.WithdrawalRequest;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.entity.WithdrawalReason;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.repository.WithdrawalFeedbackRepository;
import com.example.benefit.domain.member.service.WithdrawalService;
import com.example.benefit.privacy.PrivacySuspensionService;
import com.example.benefit.privacy.SuspensionRequestStatus;
import com.example.benefit.privacy.dto.SuspensionRequestCreateRequest;
import com.example.benefit.privacy.dto.SuspensionRequestProcessRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 탈퇴 이유(API-026)와 개인정보 처리 정지 요청.
 */
@SpringBootTest
@Transactional
class PrivacyRequestTest {

    @Autowired MemberRepository memberRepository;
    @Autowired WithdrawalFeedbackRepository feedbackRepository;
    @Autowired WithdrawalService withdrawalService;
    @Autowired JwtProvider jwtProvider;
    @Autowired PrivacySuspensionService suspensionService;

    private Member member(String providerId) {
        return memberRepository.save(Member.socialSignup(
                SocialProvider.KAKAO, providerId, null, null, YearMonth.of(2000, 1), Instant.now()));
    }

    @Test
    void withdrawal_reason_is_saved_without_member_link_and_is_optional() {
        Member a = member("k-1");
        Member b = member("k-2");

        withdrawalService.withdraw(a.getId(), jwtProvider.createReauthToken(a.getId()),
                new WithdrawalRequest(WithdrawalReason.OTHER, " 그냥요 "));
        withdrawalService.withdraw(b.getId(), jwtProvider.createReauthToken(b.getId()), null);

        assertThat(feedbackRepository.findAll()).singleElement().satisfies(f -> {
            assertThat(f.getReason()).isEqualTo(WithdrawalReason.OTHER);
            assertThat(f.getDetail()).isEqualTo("그냥요");
        });
    }

    @Test
    void suspension_request_flow() {
        var created = suspensionService.create(5L, new SuspensionRequestCreateRequest("맞춤 판정에 내 소득 정보를 쓰지 말아 주세요"));
        assertThat(created.status()).isEqualTo(SuspensionRequestStatus.RECEIVED);
        assertThat(created.dueAt()).isAfter(created.createdAt());

        // 처리 전 요청이 있으면 또 못 보낸다
        assertThatThrownBy(() -> suspensionService.create(5L, new SuspensionRequestCreateRequest("또")))
                .isInstanceOf(ApiException.class);

        var processed = suspensionService.process(created.requestId(),
                new SuspensionRequestProcessRequest(SuspensionRequestStatus.COMPLETED, "소득 정보 판정 사용을 멈췄어요"), "operator-1");
        assertThat(processed.processedAt()).isNotNull();
        assertThat(suspensionService.myRequests(5L)).singleElement()
                .satisfies(r -> assertThat(r.resultMessage()).isEqualTo("소득 정보 판정 사용을 멈췄어요"));
        assertThatThrownBy(() -> suspensionService.process(created.requestId(),
                new SuspensionRequestProcessRequest(SuspensionRequestStatus.REJECTED, "x"), "operator-1")).isInstanceOf(ApiException.class);

        // 처리 후에는 새로 요청할 수 있다
        assertThat(suspensionService.create(5L, new SuspensionRequestCreateRequest("알림 처리도 멈춰 주세요")).status())
                .isEqualTo(SuspensionRequestStatus.RECEIVED);
    }
}
