package com.example.benefit.domain.auth.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.auth.entity.RefreshToken;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.auth.repository.RefreshTokenRepository;
import com.example.benefit.domain.auth.support.SecureTokens;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Access·Refresh 토큰 발급과 Refresh 회전 (API-007·008).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthTokenService {

    private final JwtProvider jwtProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final MemberRepository memberRepository;
    private final AuthProperties properties;

    /** 호출하는 쪽 트랜잭션 안에서 Refresh 토큰을 저장한다. */
    @Transactional
    public IssuedTokens issue(Member member) {
        Instant now = Instant.now();
        String accessToken = jwtProvider.createAccessToken(member.getId(), member.getRole());
        String rawRefresh = SecureTokens.generate(SecureTokens.REFRESH_PREFIX);
        refreshTokenRepository.save(new RefreshToken(
                member.getId(), SecureTokens.hash(rawRefresh), now.plus(properties.refreshTokenTtl()), now));
        return new IssuedTokens(accessToken, jwtProvider.accessTokenTtl().toSeconds(), rawRefresh,
                properties.refreshTokenTtl());
    }

    /**
     * Refresh 토큰을 쓰고 새것으로 바꾼다. 이미 쓴(회전된) 토큰이 다시 오면 탈취로 보고 그 회원의 Refresh 토큰을 모두 폐기한다.
     * 폐기는 예외를 던져도 롤백되지 않아야 하므로 ApiException은 롤백 대상에서 뺀다.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedTokens rotate(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        Instant now = Instant.now();
        RefreshToken token = refreshTokenRepository.findByTokenHash(SecureTokens.hash(rawRefreshToken))
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (token.isConsumed()) {
            int revoked = refreshTokenRepository.revokeAllByMemberId(token.getMemberId(), now);
            log.warn("이미 사용한 Refresh 토큰 재사용 감지 memberId={} revoked={}", token.getMemberId(), revoked);
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        if (token.isExpired(now)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        Member member = memberRepository.findById(token.getMemberId())
                .filter(Member::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        token.markUsed(now);
        return issue(member);
    }

    /** 로그아웃: 이 회원의 Refresh 토큰이면 폐기한다. 없거나 남의 것이면 아무것도 하지 않는다. */
    @Transactional
    public void revoke(String rawRefreshToken, Long memberId) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(SecureTokens.hash(rawRefreshToken))
                .filter(token -> token.getMemberId().equals(memberId))
                .ifPresent(token -> token.revoke(Instant.now()));
    }

    /** 비밀번호 변경·재설정·탈퇴 때 모든 기기의 로그인을 끊는다. */
    @Transactional
    public void revokeAll(Long memberId) {
        refreshTokenRepository.revokeAllByMemberId(memberId, Instant.now());
    }

    public record IssuedTokens(String accessToken, long expiresIn, String refreshToken, Duration refreshTokenTtl) {
    }
}
