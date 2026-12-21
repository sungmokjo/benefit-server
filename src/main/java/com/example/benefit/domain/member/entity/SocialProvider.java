package com.example.benefit.domain.member.entity;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;

import java.util.Locale;

public enum SocialProvider {
    KAKAO,
    NAVER;

    /** 경로 변수(kakao, KAKAO 등)를 받아 변환한다. */
    public static SocialProvider from(String value) {
        if (value == null) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "지원하지 않는 소셜 로그인이에요",
                    java.util.List.of(new ApiException.FieldError("provider", "UNSUPPORTED", "KAKAO, NAVER 중 하나예요")));
        }
    }
}
