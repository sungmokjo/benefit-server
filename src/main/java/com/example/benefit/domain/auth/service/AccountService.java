package com.example.benefit.domain.auth.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.dto.AccountResponse;
import com.example.benefit.domain.auth.dto.SocialLinkResponse;
import com.example.benefit.domain.auth.support.KstTime;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.repository.SocialAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** API-112 계정 정보 조회 */
@Service
@RequiredArgsConstructor
public class AccountService {

    private final MemberRepository memberRepository;
    private final SocialAccountRepository socialAccountRepository;

    @Transactional(readOnly = true)
    public AccountResponse get(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        List<SocialLinkResponse> links = socialAccountRepository.findAllByMemberIdOrderByCreatedAtAsc(memberId).stream()
                .map(account -> new SocialLinkResponse(account.getProvider(), KstTime.of(account.getCreatedAt())))
                .toList();
        return new AccountResponse(
                member.getId(),
                member.getEmail(),
                member.getRole(),
                links,
                KstTime.of(member.getCreatedAt()));
    }
}
