package com.example.benefit.global.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값을 다시 확인해 주세요"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요해요"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없어요"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 정보를 찾을 수 없어요"),
    POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, "정책을 찾을 수 없어요"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청이에요"),
    NEGATIVE_INCOME(HttpStatus.BAD_REQUEST, "소득은 0원 이상으로 입력해 주세요"),
    SAME_REVIEWER_NOT_ALLOWED(HttpStatus.FORBIDDEN, "직접 등록한 기준값은 다른 운영자가 승인해야 해요"),
    REFERENCE_PERIOD_OVERLAP(HttpStatus.CONFLICT, "같은 유형의 활성 기준과 적용 기간이 겹쳐요"),
    REFERENCE_NOT_DRAFT(HttpStatus.CONFLICT, "승인 대기 중인 기준값만 승인할 수 있어요"),
    EVIDENCE_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT, "출처 등 근거 정보를 함께 넣어 주세요"),
    INCOME_NOT_ENTERED(HttpStatus.UNPROCESSABLE_CONTENT, "가구원 수와 소득을 먼저 입력해 주세요"),
    REFERENCE_VALUE_NOT_FOUND(HttpStatus.INTERNAL_SERVER_ERROR, "소득 기준값을 준비하고 있어요. 잠시 후 다시 시도해 주세요"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 생겼어요. 잠시 후 다시 시도해 주세요");

    private final HttpStatus status;
    private final String userMessage;
}
