package com.example.benefit.common.error;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.UUID;

/**
 * 전역 예외 처리 (명세 12장). 스택 트레이스·개인정보는 응답에 넣지 않고 traceId만 준다.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException ex) {
        List<ErrorResponse.FieldError> fieldErrors = ex.fieldErrors().stream()
                .map(f -> new ErrorResponse.FieldError(f.field(), f.reason(), f.message()))
                .toList();
        return build(ex.errorCode(), ex.getMessage(), fieldErrors);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        List<ErrorResponse.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> new ErrorResponse.FieldError(f.getField(), f.getCode(), f.getDefaultMessage()))
                .toList();
        return build(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(), fieldErrors);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        return build(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.userMessage(), List.of());
    }

    private ResponseEntity<ErrorResponse> build(ErrorCode code, String message, List<ErrorResponse.FieldError> fieldErrors) {
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        ErrorResponse body = ErrorResponse.of(code, message, fieldErrors, traceId);
        return ResponseEntity.status(code.status()).body(body);
    }
}
