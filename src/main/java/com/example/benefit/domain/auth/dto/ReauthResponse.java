package com.example.benefit.domain.auth.dto;

/** API-009 */
public record ReauthResponse(String reauthToken, long expiresIn) {
}
