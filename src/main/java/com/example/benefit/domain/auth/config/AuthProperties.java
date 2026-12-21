package com.example.benefit.domain.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * 인증 설정 (application.yaml의 benefit.auth).
 */
@ConfigurationProperties("benefit.auth")
public record AuthProperties(
        @DefaultValue Jwt jwt,
        @DefaultValue("14d") Duration refreshTokenTtl,
        @DefaultValue("true") boolean secureCookie,
        @DefaultValue("false") boolean devHeaderEnabled,
        @DefaultValue Social social
) {

    public record Jwt(
            String secret,
            @DefaultValue("15m") Duration accessTokenTtl,
            @DefaultValue("10m") Duration signupTokenTtl,
            @DefaultValue("5m") Duration reauthTokenTtl
    ) {
    }

    public record Social(@DefaultValue Client kakao, @DefaultValue Client naver) {
    }

    /** clientSecret: 카카오는 선택(콘솔에서 사용 설정했을 때), 네이버는 필수. */
    public record Client(String clientId, String clientSecret) {

        public boolean configured() {
            return clientId != null && !clientId.isBlank();
        }
    }
}
