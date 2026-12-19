package com.example.benefit.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 실패 응답 공통 포맷 (명세 3장).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(Error error, String traceId) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Error(String code, String message, List<FieldError> fieldErrors) {
    }

    public record FieldError(String field, String reason, String message) {
    }

    public static ErrorResponse of(ErrorCode code, String message, List<FieldError> fieldErrors, String traceId) {
        List<FieldError> errors = (fieldErrors == null || fieldErrors.isEmpty()) ? null : fieldErrors;
        return new ErrorResponse(new Error(code.name(), message, errors), traceId);
    }
}
