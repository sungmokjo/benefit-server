package com.example.benefit.domain.auth.dto;

import com.example.benefit.domain.auth.service.LoginOnboardingStatus;
import com.example.benefit.domain.member.entity.MemberRole;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * API-005. 기존 회원이면 토큰 필드, 신규 회원이면 signupToken·emailProvided만 준다(명세의 두 가지 응답).
 * 이메일 로그인(API-004)을 쓰지 않으므로 그 응답에 있던 reconsentRequired·role을 여기서 준다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SocialLoginResponse(
        String accessToken,
        String tokenType,
        Long expiresIn,
        boolean signupRequired,
        LoginOnboardingStatus onboardingStatus,
        Boolean reconsentRequired,
        MemberRole role,
        String signupToken,
        Boolean emailProvided
) {

    public static SocialLoginResponse existing(String accessToken, long expiresIn, LoginOnboardingStatus status,
                                               boolean reconsentRequired, MemberRole role) {
        return new SocialLoginResponse(accessToken, "Bearer", expiresIn, false, status, reconsentRequired, role,
                null, null);
    }

    public static SocialLoginResponse signupRequired(String signupToken, boolean emailProvided) {
        return new SocialLoginResponse(null, null, null, true, null, null, null, signupToken, emailProvided);
    }
}
