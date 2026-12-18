package com.example.benefit.global.error;

import java.util.List;
import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<FieldErrorDetail> fieldErrors;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, List.of());
    }

    public BusinessException(ErrorCode errorCode, List<FieldErrorDetail> fieldErrors) {
        super(errorCode.name());
        this.errorCode = errorCode;
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public static BusinessException invalidField(String field, String reason, String message) {
        return new BusinessException(ErrorCode.INVALID_INPUT, List.of(new FieldErrorDetail(field, reason, message)));
    }
}
