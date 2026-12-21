package com.example.benefit.legal;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;

import java.util.List;
import java.util.Locale;

/**
 * 약관·정책 문서 종류 (S17 약관·정책, S02 가입 동의 화면의 "전문 보기").
 * 동의 항목(ConsentType, ONB-02)과 같은 이름을 쓰고, 개인정보 처리방침을 더했다.
 */
public enum LegalDocumentType {
    TERMS("서비스 이용약관"),
    PRIVACY_POLICY("개인정보 처리방침"),
    PRIVACY_REQUIRED("개인정보 수집·이용 동의"),
    SENSITIVE("민감정보 처리 동의"),
    NOTIFICATION("맞춤 알림 수신 동의"),
    DOCUMENT_UPLOAD("서류 업로드 처리 동의");

    private final String label;

    LegalDocumentType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 경로 값(terms, privacy-policy, PRIVACY_POLICY 등)을 바꾼다. 없는 값이면 404. */
    public static LegalDocumentType from(String value) {
        try {
            return valueOf(value.trim().replace('-', '_').toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.userMessage(),
                    List.of(new ApiException.FieldError("type", "UNSUPPORTED", "없는 문서 종류예요")));
        }
    }
}
