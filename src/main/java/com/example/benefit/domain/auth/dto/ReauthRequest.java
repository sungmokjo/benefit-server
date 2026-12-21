package com.example.benefit.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * API-009 재인증. 소셜 로그인만 쓰므로 소셜 인가 코드로 본인을 다시 확인한다.
 * provider·redirectUri·state는 명세에 없지만 소셜 서버 토큰 교환에 필요해 받는다
 * (provider는 연결된 소셜이 하나뿐이면 생략 가능, state는 네이버만 사용).
 */
public record ReauthRequest(
        @NotBlank String authorizationCode,
        @NotBlank String redirectUri,
        String provider,
        String state
) {
}
