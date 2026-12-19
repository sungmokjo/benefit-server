package com.example.benefit.common.error;

import java.util.List;

/**
 * 서비스 계층에서 던지는 애플리케이션 예외.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<FieldError> fieldErrors;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.userMessage(), List.of());
    }

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of());
    }

    public ApiException(ErrorCode errorCode, List<FieldError> fieldErrors) {
        this(errorCode, errorCode.userMessage(), fieldErrors);
    }

    public ApiException(ErrorCode errorCode, String message, List<FieldError> fieldErrors) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = fieldErrors;
    }

    /** 필드 하나가 잘못된 400 INVALID_INPUT. reason은 {@link FieldErrorReason} 값. */
    public static ApiException invalidField(String field, String reason, String message) {
        return new ApiException(ErrorCode.INVALID_INPUT, List.of(new FieldError(field, reason, message)));
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public List<FieldError> fieldErrors() {
        return fieldErrors;
    }

    public record FieldError(String field, String reason, String message) {
    }
}
