package com.example.benefit.domain.auth.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.dto.ReauthRequest;
import com.example.benefit.domain.auth.dto.ReauthResponse;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.auth.social.SocialClients;
import com.example.benefit.domain.auth.social.SocialUserInfo;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * API-009 재인증. 탈퇴(API-026) 같은 되돌릴 수 없는 작업 전에 가입한 소셜로 한 번 더 로그인받고 5분짜리 재인증 토큰을 준다.
 * 다른 API는 {@link #requireValidToken(String, Long)}으로 X-Reauth-Token 헤더를 확인한다.
 */
@Service
@RequiredArgsConstructor
public class ReauthService {

    public static final String HEADER = "X-Reauth-Token";

    private final MemberRepository memberRepository;
    private final SocialClients socialClients;
    private final JwtProvider jwtProvider;

    @Transactional(readOnly = true)
    public ReauthResponse reauthenticate(Long memberId, ReauthRequest request) {
        Member member = memberRepository.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));

        SocialUserInfo user = socialClients.fetchUser(
                member.getProvider(), request.authorizationCode(), request.redirectUri(), request.state());
        if (!member.getProviderId().equals(user.providerId())) {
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
}
