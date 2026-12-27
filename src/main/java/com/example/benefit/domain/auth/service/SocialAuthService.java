package com.example.benefit.domain.auth.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.dto.SocialLoginRequest;
import com.example.benefit.domain.auth.dto.SocialLoginResponse;
import com.example.benefit.domain.auth.dto.SocialSignupRequest;
import com.example.benefit.domain.auth.dto.SocialSignupResponse;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.auth.social.SocialClients;
import com.example.benefit.domain.auth.social.SocialUserInfo;
import com.example.benefit.domain.auth.support.SignupRules;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.YearMonth;
import java.util.Optional;

/**
 * 카카오·네이버 소셜 로그인·가입 (API-005·006).
 * 회원은 (provider + provider_id)로 식별한다. 같은 사람이 카카오·네이버로 각각 가입하면 별개 회원이다.
 */
@Service
@RequiredArgsConstructor
public class SocialAuthService {

    private final SocialClients socialClients;
    private final MemberRepository memberRepository;
    private final JwtProvider jwtProvider;
    private final AuthTokenService tokenService;
    private final ObjectProvider<MemberOnboardingReader> onboardingReader;
    private final TransactionTemplate transactionTemplate;

    /**
     * API-005 소셜 로그인. 가입한 회원이면 로그인, 처음 오는 계정이면 가입 토큰(10분)을 준다.
     *
     * <p>소셜 서버의 답은 트랜잭션 밖에서 기다린다. 안에서 기다리면 그동안 DB 연결을 잡고 있어서, 소셜 서버가 느려졌을 때
     * 로그인 몇 건이 연결을 다 차지해 로그인과 상관없는 화면까지 멈춘다.
     */
    public AuthResult<SocialLoginResponse> login(SocialProvider provider, SocialLoginRequest request) {
        SocialUserInfo user = socialClients.fetchUser(
                provider, request.authorizationCode(), request.redirectUri(), request.state());
        return transactionTemplate.execute(status -> loginOrStartSignup(provider, user));
    }

    private AuthResult<SocialLoginResponse> loginOrStartSignup(SocialProvider provider, SocialUserInfo user) {
        Optional<Member> found = memberRepository.findByProviderAndProviderId(provider, user.providerId())
                .filter(Member::isActive);
        if (found.isPresent()) {
            Member member = found.get();
            AuthTokenService.IssuedTokens tokens = tokenService.issue(member);
            MemberOnboardingReader reader = onboarding();
            return new AuthResult<>(SocialLoginResponse.existing(
                    tokens.accessToken(), tokens.expiresIn(),
                    reader.onboardingStatus(member.getId()),
                    reader.reconsentRequired(member.getId()),
                    member.getRole()), tokens);
        }

        String email = SignupRules.normalizeEmail(user.email());
        String signupToken = jwtProvider.createSignupToken(user, email);
        return new AuthResult<>(SocialLoginResponse.signupRequired(signupToken, email != null), null);
    }

    /**
     * API-006 소셜 회원가입 완료. 탈퇴한 소셜 계정으로 다시 오면(행이 지워진 상태) 새 계정으로 만든다.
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

        if (memberRepository.existsByProviderAndProviderId(claims.provider(), claims.providerId())) {
            throw new ApiException(ErrorCode.ALREADY_SIGNED_UP);
        }
        String email = claims.email() != null ? claims.email() : SignupRules.normalizeEmail(request.email());

        Member member;
        try {
            member = memberRepository.saveAndFlush(Member.socialSignup(
                    claims.provider(), claims.providerId(), email, claims.name(), birth, Instant.now()));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.ALREADY_SIGNED_UP);
        }

        AuthTokenService.IssuedTokens tokens = tokenService.issue(member);
        return new AuthResult<>(new SocialSignupResponse(
                tokens.accessToken(), "Bearer", tokens.expiresIn(), member.getId(),
                LoginOnboardingStatus.CONSENT_REQUIRED), tokens);
    }

    private MemberOnboardingReader onboarding() {
        return onboardingReader.getIfAvailable(() -> MemberOnboardingReader.DEFAULT);
    }
}
