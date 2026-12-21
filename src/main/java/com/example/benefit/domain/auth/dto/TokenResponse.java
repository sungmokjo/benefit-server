package com.example.benefit.domain.auth.dto;

/** API-007 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    public static TokenResponse of(String accessToken, long expiresIn) {
        return new TokenResponse(accessToken, "Bearer", expiresIn);
    }
}
