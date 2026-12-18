package com.example.benefit.global.error;

import java.util.List;

public record ErrorResponse(ErrorBody error, String traceId) {

    public record ErrorBody(String code, String message, List<FieldErrorDetail> fieldErrors) {
    }

    public static ErrorResponse of(ErrorCode errorCode, List<FieldErrorDetail> fieldErrors, String traceId) {
        return new ErrorResponse(
                new ErrorBody(errorCode.name(), errorCode.getUserMessage(), List.copyOf(fieldErrors)),
                traceId);
    }
}
