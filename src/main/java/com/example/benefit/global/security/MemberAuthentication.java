package com.example.benefit.global.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * 회원 인증 규약: 회원 토큰은 {@code ROLE_MEMBER} 권한을 갖고, {@link Authentication#getName()}이 회원 ID(JWT sub)다.
 * 운영자 토큰은 회원으로 취급하지 않는다.
 */
public final class MemberAuthentication {

    public static final String ROLE = "MEMBER";
    public static final String AUTHORITY = "ROLE_" + ROLE;

    private MemberAuthentication() {
    }

    public static Long memberIdOf(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        boolean member = authentication.getAuthorities().stream()
                .anyMatch(authority -> AUTHORITY.equals(authority.getAuthority()));
        if (!member) {
            return null;
        }
        try {
            return Long.valueOf(authentication.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
