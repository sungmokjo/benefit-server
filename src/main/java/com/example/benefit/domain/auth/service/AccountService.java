package com.example.benefit.domain.auth.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.dto.AccountResponse;
import com.example.benefit.domain.auth.support.KstTime;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** API-112 계정 정보 조회 */
@Service
@RequiredArgsConstructor
public class AccountService {

    private final MemberRepository memberRepository;

    @Transactional(readOnly = true)
    public AccountResponse get(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        return new AccountResponse(
                member.getId(),
                member.getProvider(),
                member.getEmail(),
                member.getName(),
                member.getRole(),
                KstTime.of(member.getCreatedAt()));
    }
}
