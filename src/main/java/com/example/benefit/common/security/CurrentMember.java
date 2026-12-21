package com.example.benefit.common.security;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 현재 로그인한 회원 식별 헬퍼.
 * 실제 JWT 발급·검증(API-001~009)은 인증 담당 영역에서 연결된다.
 * 여기서는 SecurityContext의 principal(memberId)을 꺼내 쓴다.
 */
public final class CurrentMember {

    private CurrentMember() {
    }

    public static Long id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getPrincipal() == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        try {
            return Long.valueOf(auth.getName());
        } catch (NumberFormatException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }

    /**
     * 공개 API에서 선택적 로그인 식별용. 로그인 상태가 아니면 null(오류를 던지지 않음).
     */
    public static Long idOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getPrincipal() == null) {
            return null;
        }
        try {
            return Long.valueOf(auth.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
