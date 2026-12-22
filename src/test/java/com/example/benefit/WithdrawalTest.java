package com.example.benefit;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.auth.service.AuthTokenService;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.repository.WithdrawalLogRepository;
import com.example.benefit.domain.member.service.WithdrawalService;
import com.example.benefit.domain.auth.repository.RefreshTokenRepository;
import com.example.benefit.inquiry.InquiryRepository;
import com.example.benefit.inquiry.InquiryService;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * API-026 회원 탈퇴: 재인증 확인, 회원 데이터 파기, 파기 로그.
 */
@SpringBootTest
@Transactional
class WithdrawalTest {

    @Autowired MemberRepository memberRepository;
    @Autowired RefreshTokenRepository refreshTokenRepository;
    @Autowired WithdrawalLogRepository withdrawalLogRepository;
    @Autowired InquiryRepository inquiryRepository;
    @Autowired InquiryService inquiryService;
    @Autowired AuthTokenService tokenService;
    @Autowired JwtProvider jwtProvider;
    @Autowired WithdrawalService withdrawalService;

    @Test
    void withdraw_deletes_member_data_and_leaves_only_hash_log() {
        Member member = memberRepository.save(Member.socialSignup(
                SocialProvider.KAKAO, "kakao-123", "a@example.com", "다원", YearMonth.of(2000, 1), Instant.now()));
        Long memberId = member.getId();
        tokenService.issue(member);
        inquiryService.create(memberId, new InquiryCreateRequest("ETC", "문의", "내용"));
        Member other = memberRepository.save(Member.socialSignup(
                SocialProvider.NAVER, "naver-1", null, null, YearMonth.of(2000, 1), Instant.now()));
        inquiryService.create(other.getId(), new InquiryCreateRequest("ETC", "남의 문의", "내용"));

        withdrawalService.withdraw(memberId, jwtProvider.createReauthToken(memberId), null);

        assertThat(memberRepository.findById(memberId)).isEmpty();
        assertThat(refreshTokenRepository.findAll()).noneMatch(t -> t.getMemberId().equals(memberId));
        assertThat(inquiryRepository.findAll()).extracting("memberId").containsOnly(other.getId());
        assertThat(withdrawalLogRepository.findAll()).singleElement()
                .satisfies(log -> assertThat(log.getMemberHash()).hasSize(64).doesNotContain("kakao-123"));
    }

    @Test
    void withdraw_requires_reauth_token_of_same_member() {
        Member member = memberRepository.save(Member.socialSignup(
                SocialProvider.KAKAO, "kakao-9", null, null, YearMonth.of(2000, 1), Instant.now()));

        assertThatThrownBy(() -> withdrawalService.withdraw(member.getId(), null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.REAUTH_REQUIRED));
        assertThatThrownBy(() -> withdrawalService.withdraw(member.getId(), jwtProvider.createReauthToken(999L), null))
                .isInstanceOf(ApiException.class);
        assertThat(memberRepository.findById(member.getId())).isPresent();
    }
}
