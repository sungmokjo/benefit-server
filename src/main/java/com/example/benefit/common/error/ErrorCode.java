package com.example.benefit.common.error;

import org.springframework.http.HttpStatus;

/**
 * 오류 코드 (명세 3장·12장). {@code userMessage}는 화면에 그대로 노출 가능한 문구.
 */
public enum ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값을 다시 확인해 주세요"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요해요"),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "로그인이 만료됐어요. 다시 시도해 주세요"),
    CONSENT_REQUIRED(HttpStatus.FORBIDDEN, "필수 약관 동의가 필요해요"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없어요"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 정보를 찾을 수 없어요"),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "요청이 많아요. 잠시 후 다시 시도해 주세요"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청이에요"),

    // 정책·신청/서류
    POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, "정책을 찾을 수 없어요"),
    EVIDENCE_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT, "출처 등 근거 정보를 함께 넣어 주세요"),

    // 인증·계정 (ONB-01, API-005~009·112)
    UNDER_AGE_14(HttpStatus.FORBIDDEN, "만 14세 미만은 가입할 수 없어요"),
    ALREADY_SIGNED_UP(HttpStatus.CONFLICT, "이미 가입된 소셜 계정이에요. 로그인해 주세요"),
    REAUTH_REQUIRED(HttpStatus.UNAUTHORIZED, "본인 확인을 다시 해 주세요"),
    REAUTH_FAILED(HttpStatus.UNAUTHORIZED, "로그인한 계정과 다른 소셜 계정이에요"),
    // 약관·정책 문서 (API-126·127)
    LEGAL_DOCUMENT_VERSION_EXISTS(HttpStatus.CONFLICT, "이미 등록된 문서 버전이에요"),
    // 알림 (API-053)
    NOTIFICATION_CONSENT_REQUIRED(HttpStatus.FORBIDDEN, "알림 수신에 동의해야 알림을 켤 수 있어요"),
    // 개인정보 처리 정지 요청 (PRF-02)
    SUSPENSION_REQUEST_IN_PROGRESS(HttpStatus.CONFLICT, "처리 중인 요청이 있어요. 결과가 나온 뒤 다시 요청해 주세요"),
    SUSPENSION_REQUEST_ALREADY_PROCESSED(HttpStatus.CONFLICT, "이미 처리된 요청이에요"),
    EXPORT_EXPIRED(HttpStatus.GONE, "다운로드 기간(24시간)이 지났어요. 내보내기를 다시 요청해 주세요"),
    EXTERNAL_API_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "외부 서비스 연결이 원활하지 않아요. 잠시 후 다시 시도해 주세요"),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했어요");

    private final HttpStatus status;
    private final String userMessage;

    ErrorCode(HttpStatus status, String userMessage) {
        this.status = status;
        this.userMessage = userMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String userMessage() {
        return userMessage;
    }
}
