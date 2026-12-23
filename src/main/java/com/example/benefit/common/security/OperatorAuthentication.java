package com.example.benefit.common.security;

import org.springframework.security.core.Authentication;

/**
 * 운영자 인증 규약: 운영자 토큰은 {@code ROLE_ADMIN}으로 시작하는 권한을 갖고, {@link Authentication#getName()}이 운영자 ID다.
 */
public final class OperatorAuthentication {

    private static final String AUTHORITY_PREFIX = "ROLE_" + SecurityConfig.ADMIN_ROLE;

    private OperatorAuthentication() {
    }

    /** 로그인하지 않았거나(null) 회원이면 false. */
    public static boolean isOperator(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> String.valueOf(authority.getAuthority()).startsWith(AUTHORITY_PREFIX));
    }
}
