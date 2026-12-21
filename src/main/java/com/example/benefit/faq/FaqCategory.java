package com.example.benefit.faq;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;

import java.util.List;
import java.util.Locale;

/**
 * FAQ 분류 (S16).
 */
public enum FaqCategory {
    ACCOUNT("회원·계정"),
    BENEFIT("혜택·정책 정보"),
    JUDGMENT("자격 판정"),
    APPLICATION("신청·서류"),
    PRIVACY("개인정보"),
    ETC("기타");

    private final String label;

    FaqCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 쿼리 파라미터 값을 바꾼다. 없는 값이면 400. */
    public static FaqCategory from(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                    List.of(new ApiException.FieldError("category", "FORMAT", "없는 분류예요")));
        }
    }
}
