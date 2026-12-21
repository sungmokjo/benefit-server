package com.example.benefit.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * API-009 재인증. 가입한 소셜(회원의 provider)로 받은 인가 코드로 본인을 다시 확인한다.
 * redirectUri·state는 명세에 없지만 소셜 서버 토큰 교환에 필요해 받는다(state는 네이버만 사용).
 */
public record ReauthRequest(
        @NotBlank String authorizationCode,
        @NotBlank String redirectUri,
        String state
) {
}
