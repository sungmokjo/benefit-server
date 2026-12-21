package com.example.benefit.inquiry;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;

import java.util.List;
import java.util.Locale;

/**
 * 1:1 문의 분류 (S16).
 */
public enum InquiryCategory {
    ACCOUNT("회원·계정"),
    BENEFIT("혜택·정책 정보"),
    JUDGMENT("자격 판정"),
    APPLICATION("신청·서류"),
    BUG("오류·불편"),
    ETC("기타");

    private final String label;

    InquiryCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 요청 값을 바꾼다. 없는 값이면 400. */
    public static InquiryCategory from(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                    List.of(new ApiException.FieldError("category", "FORMAT", "없는 분류예요")));
        }
    }
}
