package com.example.benefit.domain.auth.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.dto.ReauthRequest;
import com.example.benefit.domain.auth.dto.ReauthResponse;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.auth.social.SocialClients;
import com.example.benefit.domain.auth.social.SocialUserInfo;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialAccount;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.repository.SocialAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * API-009 재인증. 탈퇴(API-026) 같은 되돌릴 수 없는 작업 전에 소셜 로그인을 한 번 더 받고 5분짜리 재인증 토큰을 준다.
 * 다른 API는 {@link #requireValidToken(String, Long)}으로 X-Reauth-Token 헤더를 확인한다.
 */
@Service
@RequiredArgsConstructor
public class ReauthService {

    public static final String HEADER = "X-Reauth-Token";

    private final MemberRepository memberRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final SocialClients socialClients;
    private final JwtProvider jwtProvider;

    @Transactional(readOnly = true)
    public ReauthResponse reauthenticate(Long memberId, ReauthRequest request) {
        Member member = memberRepository.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));

        SocialProvider provider = resolveProvider(member, request.provider());
        SocialUserInfo user = socialClients.fetchUser(
                provider, request.authorizationCode(), request.redirectUri(), request.state());
        boolean sameAccount = socialAccountRepository
                .findByProviderAndProviderUserId(provider, user.providerUserId())
                .map(account -> account.getMemberId().equals(member.getId()))
                .orElse(false);
        if (!sameAccount) {
            throw new ApiException(ErrorCode.REAUTH_FAILED);
        }
        return new ReauthResponse(jwtProvider.createReauthToken(member.getId()),
                jwtProvider.reauthTokenTtl().toSeconds());
    }

    /** 재인증 토큰이 없거나 만료·위조면 401 REAUTH_REQUIRED. */
    public void requireValidToken(String reauthToken, Long memberId) {
        if (!jwtProvider.isValidReauthToken(reauthToken, memberId)) {
            throw new ApiException(ErrorCode.REAUTH_REQUIRED);
        }
    }

    private SocialProvider resolveProvider(Member member, String requested) {
        if (requested != null && !requested.isBlank()) {
            return SocialProvider.from(requested);
        }
        List<SocialAccount> links = socialAccountRepository.findAllByMemberIdOrderByCreatedAtAsc(member.getId());
        if (links.size() == 1) {
            return links.get(0).getProvider();
        }
        throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                List.of(new ApiException.FieldError("provider", "REQUIRED", "재인증할 소셜 계정을 골라 주세요")));
    }
}
