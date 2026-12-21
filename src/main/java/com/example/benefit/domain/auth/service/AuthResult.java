package com.example.benefit.domain.auth.service;

/**
 * 응답 본문과, 쿠키로 내려줄 토큰을 함께 담는다. 토큰이 없으면(가입 필요) tokens는 null.
 */
public record AuthResult<T>(T body, AuthTokenService.IssuedTokens tokens) {
}
