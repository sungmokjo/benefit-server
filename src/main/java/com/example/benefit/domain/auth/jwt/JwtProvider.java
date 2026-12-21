package com.example.benefit.domain.auth.jwt;

import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.member.entity.MemberRole;
import com.example.benefit.domain.auth.social.SocialUserInfo;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * 서버가 서명하는 JWT 세 종류를 만든다.
 * <ul>
 *     <li>access — Access 토큰(15분). sub = 회원 ID, role</li>
 *     <li>signup — 소셜 가입 토큰(10분, API-005 → 006)</li>
 *     <li>reauth — 재인증 토큰(5분, API-009 → X-Reauth-Token)</li>
 * </ul>
 * typ 클레임으로 종류를 구분해 다른 용도로 쓰지 못하게 한다.
 */
@Component
public class JwtProvider {

    private static final String TYP = "typ";
    private static final String TYP_ACCESS = "access";
    private static final String TYP_SIGNUP = "signup";
    private static final String TYP_REAUTH = "reauth";
    private static final String ROLE = "role";
    private static final String PROVIDER = "provider";
    private static final String PROVIDER_USER_ID = "pid";
    private static final String EMAIL = "email";
    private static final String NAME = "name";

    private final JwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final AuthProperties.Jwt props;

    public JwtProvider(AuthProperties properties) {
        this.props = properties.jwt();
        String secret = props.secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("benefit.auth.jwt.secret(JWT_SECRET)은 32바이트 이상이어야 합니다");
        }
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        // 만료는 아래 decode()에서 직접 본다(만료와 위조를 구분해 TOKEN_EXPIRED를 주기 위해).
        this.decoder.setJwtValidator(jwt -> OAuth2TokenValidatorResult.success());
    }

    public Duration accessTokenTtl() {
        return props.accessTokenTtl();
    }

    public String createAccessToken(Long memberId, MemberRole role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(memberId))
                .issuedAt(now)
                .expiresAt(now.plus(props.accessTokenTtl()))
                .claim(TYP, TYP_ACCESS)
                .claim(ROLE, role.name())
                .build();
        return encode(claims);
    }

    public AccessClaims parseAccessToken(String token) {
        Jwt jwt = decode(token, TYP_ACCESS);
        try {
            Long memberId = Long.valueOf(jwt.getSubject());
            MemberRole role = MemberRole.valueOf(jwt.getClaimAsString(ROLE));
            return new AccessClaims(memberId, role);
        } catch (RuntimeException e) {
            throw new InvalidJwtException(false);
        }
    }

    public String createSignupToken(SocialUserInfo user, String email) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.signupTokenTtl()))
                .claim(TYP, TYP_SIGNUP)
                .claim(PROVIDER, user.provider().name())
                .claim(PROVIDER_USER_ID, user.providerId());
        if (email != null) {
            builder.claim(EMAIL, email);
        }
        if (user.name() != null) {
            builder.claim(NAME, user.name());
        }
        return encode(builder.build());
    }

    public SignupClaims parseSignupToken(String token) {
        Jwt jwt = decode(token, TYP_SIGNUP);
        try {
            return new SignupClaims(
                    SocialProvider.valueOf(jwt.getClaimAsString(PROVIDER)),
                    jwt.getClaimAsString(PROVIDER_USER_ID),
                    jwt.getClaimAsString(EMAIL),
                    jwt.getClaimAsString(NAME));
        } catch (RuntimeException e) {
            throw new InvalidJwtException(false);
        }
    }

    public String createReauthToken(Long memberId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(memberId))
                .issuedAt(now)
                .expiresAt(now.plus(props.reauthTokenTtl()))
                .claim(TYP, TYP_REAUTH)
                .build();
        return encode(claims);
    }

    public Duration reauthTokenTtl() {
        return props.reauthTokenTtl();
    }

    /** 재인증 토큰이 이 회원 것이고 아직 유효하면 true. */
    public boolean isValidReauthToken(String token, Long memberId) {
        if (token == null || token.isBlank()) {
            return false;
        }
        try {
            Jwt jwt = decode(token, TYP_REAUTH);
            return String.valueOf(memberId).equals(jwt.getSubject());
        } catch (InvalidJwtException e) {
            return false;
        }
    }

    private String encode(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private Jwt decode(String token, String expectedTyp) {
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (JwtException e) {
            throw new InvalidJwtException(false);
        }
        if (!expectedTyp.equals(jwt.getClaimAsString(TYP))) {
            throw new InvalidJwtException(false);
        }
        Instant expiresAt = jwt.getExpiresAt();
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            throw new InvalidJwtException(true);
        }
        return jwt;
    }

    public record AccessClaims(Long memberId, MemberRole role) {
    }

    public record SignupClaims(SocialProvider provider, String providerId, String email, String name) {
    }

    /** 위조·형식 오류(expired=false) 또는 만료(expired=true). */
    public static class InvalidJwtException extends RuntimeException {

        private final boolean expired;

        public InvalidJwtException(boolean expired) {
            super(expired ? "jwt expired" : "jwt invalid", null, false, false);
            this.expired = expired;
        }

        public boolean isExpired() {
            return expired;
        }
    }
}
