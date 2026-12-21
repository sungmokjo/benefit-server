package com.example.benefit.domain.auth.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.dto.SocialLinkResponse;
import com.example.benefit.domain.auth.dto.SocialLoginRequest;
import com.example.benefit.domain.auth.dto.SocialLoginResponse;
import com.example.benefit.domain.auth.dto.SocialSignupRequest;
import com.example.benefit.domain.auth.dto.SocialSignupResponse;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.auth.social.SocialClients;
import com.example.benefit.domain.auth.social.SocialUserInfo;
import com.example.benefit.domain.auth.support.KstTime;
import com.example.benefit.domain.auth.support.SignupRules;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialAccount;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.repository.SocialAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.util.Optional;

/**
 * 카카오·네이버 소셜 로그인·가입·계정 연결 (API-005·006·113·114).
 */
@Service
@RequiredArgsConstructor
public class SocialAuthService {

    private final SocialClients socialClients;
    private final SocialAccountRepository socialAccountRepository;
    private final MemberRepository memberRepository;
    private final JwtProvider jwtProvider;
    private final AuthTokenService tokenService;
    private final ObjectProvider<MemberOnboardingReader> onboardingReader;

    /**
     * API-005 소셜 로그인. 연결된 회원이 있으면 로그인, 처음 오는 계정이면 가입 토큰(10분)을 준다.
     * 소셜 이메일이 다른 소셜로 가입한 계정에 이미 있으면 409 — 그 계정으로 로그인한 뒤 연결(API-113)하도록 안내한다.
     */
    @Transactional
    public AuthResult<SocialLoginResponse> login(SocialProvider provider, SocialLoginRequest request) {
        SocialUserInfo user = socialClients.fetchUser(
                provider, request.authorizationCode(), request.redirectUri(), request.state());

        Optional<SocialAccount> linked =
                socialAccountRepository.findByProviderAndProviderUserId(provider, user.providerUserId());
        if (linked.isPresent()) {
            Member member = memberRepository.findById(linked.get().getMemberId())
                    .filter(Member::isActive)
                    .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
            AuthTokenService.IssuedTokens tokens = tokenService.issue(member);
            MemberOnboardingReader reader = onboarding();
            return new AuthResult<>(SocialLoginResponse.existing(
                    tokens.accessToken(), tokens.expiresIn(),
                    reader.onboardingStatus(member.getId()),
                    reader.reconsentRequired(member.getId()),
                    member.getRole()), tokens);
        }

        String email = SignupRules.normalizeEmail(user.email());
        if (email != null && memberRepository.existsByEmail(email)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }
        String signupToken = jwtProvider.createSignupToken(provider, user.providerUserId(), email);
        return new AuthResult<>(SocialLoginResponse.signupRequired(signupToken, email != null), null);
    }

    /**
     * API-006 소셜 회원가입 완료. 탈퇴한 소셜 계정으로 다시 오면(연결 행이 지워진 상태) 새 계정으로 만든다.
     */
    @Transactional
    public AuthResult<SocialSignupResponse> signup(SocialSignupRequest request) {
        JwtProvider.SignupClaims claims;
        try {
            claims = jwtProvider.parseSignupToken(request.signupToken());
        } catch (JwtProvider.InvalidJwtException e) {
            throw new ApiException(ErrorCode.REAUTH_REQUIRED);
        }
        YearMonth birth = SignupRules.parseBirthYearMonth(request.birthYearMonth());
        SignupRules.requireAtLeast14(birth);

        if (socialAccountRepository.findByProviderAndProviderUserId(claims.provider(), claims.providerUserId()).isPresent()) {
            throw new ApiException(ErrorCode.SOCIAL_ALREADY_LINKED);
        }

        String email = claims.email() != null ? claims.email() : SignupRules.normalizeEmail(request.email());
        if (email != null && memberRepository.existsByEmail(email)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }

        Instant now = Instant.now();
        Member member;
        try {
            member = memberRepository.saveAndFlush(Member.socialSignup(email, birth, now));
            socialAccountRepository.saveAndFlush(
                    new SocialAccount(member.getId(), claims.provider(), claims.providerUserId(), now));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }

        AuthTokenService.IssuedTokens tokens = tokenService.issue(member);
        return new AuthResult<>(new SocialSignupResponse(
                tokens.accessToken(), "Bearer", tokens.expiresIn(), member.getId(),
                LoginOnboardingStatus.CONSENT_REQUIRED), tokens);
    }

    /** API-113 로그인한 회원에 다른 소셜 계정을 연결한다. */
    @Transactional
    public SocialLinkResponse link(Long memberId, SocialProvider provider, SocialLoginRequest request) {
        Member member = activeMember(memberId);
        if (socialAccountRepository.findByMemberIdAndProvider(member.getId(), provider).isPresent()) {
            throw new ApiException(ErrorCode.SOCIAL_ALREADY_LINKED);
        }
        SocialUserInfo user = socialClients.fetchUser(
                provider, request.authorizationCode(), request.redirectUri(), request.state());
        if (socialAccountRepository.findByProviderAndProviderUserId(provider, user.providerUserId()).isPresent()) {
            // 이 소셜 계정이 다른 회원에 이미 연결돼 있다
            throw new ApiException(ErrorCode.SOCIAL_ALREADY_LINKED);
        }
        Instant now = Instant.now();
        try {
            SocialAccount saved = socialAccountRepository.saveAndFlush(
                    new SocialAccount(member.getId(), provider, user.providerUserId(), now));
            return new SocialLinkResponse(saved.getProvider(), KstTime.of(saved.getCreatedAt()));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.SOCIAL_ALREADY_LINKED);
        }
    }

    /** API-114 소셜 연결 해제. 연결이 하나뿐이면 로그인할 방법이 없어지므로 막는다. */
    @Transactional
    public void unlink(Long memberId, SocialProvider provider) {
        Member member = activeMember(memberId);
        SocialAccount account = socialAccountRepository.findByMemberIdAndProvider(member.getId(), provider)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (socialAccountRepository.countByMemberId(member.getId()) <= 1) {
            throw new ApiException(ErrorCode.LAST_LOGIN_METHOD);
        }
        socialAccountRepository.delete(account);
    }

    private MemberOnboardingReader onboarding() {
        return onboardingReader.getIfAvailable(() -> MemberOnboardingReader.DEFAULT);
    }

    private Member activeMember(Long memberId) {
        return memberRepository.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }
}
