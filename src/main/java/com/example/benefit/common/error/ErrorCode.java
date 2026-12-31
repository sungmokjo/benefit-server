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
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 요청 형식이에요"),
    REQUEST_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "보낸 내용이 너무 길어요. 줄여서 다시 보내 주세요"),

    // 정책·신청/서류
    POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, "정책을 찾을 수 없어요"),
    EVIDENCE_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT, "출처 등 근거 정보를 함께 넣어 주세요"),

    // 소득·기준값
    NEGATIVE_INCOME(HttpStatus.BAD_REQUEST, "소득은 0원 이상으로 입력해 주세요"),
    INCOME_NOT_ENTERED(HttpStatus.UNPROCESSABLE_CONTENT, "가구원 수와 소득을 먼저 입력해 주세요"),
    REFERENCE_VALUE_NOT_FOUND(HttpStatus.INTERNAL_SERVER_ERROR, "소득 기준값을 준비하고 있어요. 잠시 후 다시 시도해 주세요"),
    SAME_REVIEWER_NOT_ALLOWED(HttpStatus.FORBIDDEN, "직접 등록한 기준값은 다른 운영자가 승인해야 해요"),
    REFERENCE_PERIOD_OVERLAP(HttpStatus.CONFLICT, "같은 유형의 활성 기준과 적용 기간이 겹쳐요"),
    REFERENCE_NOT_DRAFT(HttpStatus.CONFLICT, "승인 대기 중인 기준값만 승인할 수 있어요"),

    // 운영자 콘텐츠 관리 (ADM-04, API-131~148)
    VERSION_CONFLICT(HttpStatus.CONFLICT, "다른 운영자가 먼저 고쳤어요. 새로 불러온 뒤 다시 저장해 주세요"),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "지금 상태에서는 그 상태로 바꿀 수 없어요"),
    PIN_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "공지는 3개까지 상단에 고정할 수 있어요"),
    FILE_IN_USE(HttpStatus.CONFLICT, "공지나 배너에서 쓰고 있는 파일이에요"),

    // 인증·계정 (ONB-01, API-005~009·112)
    UNDER_AGE_14(HttpStatus.FORBIDDEN, "만 14세 미만은 가입할 수 없어요"),
    ALREADY_SIGNED_UP(HttpStatus.CONFLICT, "이미 가입된 소셜 계정이에요. 로그인해 주세요"),
    REAUTH_REQUIRED(HttpStatus.UNAUTHORIZED, "본인 확인을 다시 해 주세요"),
    REAUTH_FAILED(HttpStatus.UNAUTHORIZED, "로그인한 계정과 다른 소셜 계정이에요"),
    // 약관·정책 문서 (API-126·127)
    LEGAL_DOCUMENT_VERSION_EXISTS(HttpStatus.CONFLICT, "이미 등록된 문서 버전이에요"),
    // 신청 이력·받은 지원(MY-01·02), 1:1 문의
    RECORD_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "기록은 500개까지 남길 수 있어요. 지난 기록을 지우고 추가해 주세요"),
    INQUIRY_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "답변을 기다리는 문의가 20개예요. 답변을 받은 뒤 다시 남겨 주세요"),
    // 알림 (API-053)
    NOTIFICATION_CONSENT_REQUIRED(HttpStatus.FORBIDDEN, "알림 수신에 동의해야 알림을 켤 수 있어요"),
    // 개인정보 처리 정지 요청 (PRF-02)
    SUSPENSION_REQUEST_IN_PROGRESS(HttpStatus.CONFLICT, "처리 중인 요청이 있어요. 결과가 나온 뒤 다시 요청해 주세요"),
    SUSPENSION_REQUEST_ALREADY_PROCESSED(HttpStatus.CONFLICT, "이미 처리된 요청이에요"),
    EXPORT_EXPIRED(HttpStatus.GONE, "다운로드 기간(24시간)이 지났어요. 내보내기를 다시 요청해 주세요"),
    EXTERNAL_API_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "외부 서비스 연결이 원활하지 않아요. 잠시 후 다시 시도해 주세요"),

    // 수집
    COLLECTION_RUNNING(HttpStatus.CONFLICT, "같은 원천의 수집이 이미 진행 중이에요"),
    // 원천 API 호출 실패는 인증·계정의 EXTERNAL_API_FAILED(503)를 같이 쓴다

    // 비교·중복
    POLICY_SELECTION_OUT_OF_RANGE(HttpStatus.BAD_REQUEST, "비교할 정책을 1~4개 골라 주세요"),
    NOT_IN_FAVORITES(HttpStatus.CONFLICT, "관심 정책으로 등록한 정책만 비교할 수 있어요"),
    NOT_ENOUGH_POLICIES(HttpStatus.BAD_REQUEST, "중복 수혜를 확인하려면 정책이 2개 이상 필요해요"),

    // 서류 검토
    UPLOAD_CONSENT_REQUIRED(HttpStatus.FORBIDDEN, "서류 업로드 처리에 동의해야 서류를 검토할 수 있어요"),
    SENSITIVE_CONSENT_REQUIRED(HttpStatus.FORBIDDEN, "건강 정보가 담긴 서류는 민감정보 처리에 동의해야 올릴 수 있어요"),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "파일은 10MB까지 올릴 수 있어요"),
    UNSUPPORTED_FILE_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "PDF·JPG·PNG 파일만 올릴 수 있어요"),
    REVIEW_FILE_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "서류는 정책마다 5개까지 올릴 수 있어요. 지난 서류를 지우고 올려 주세요"),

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
