package com.example.benefit.common.error;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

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

    /** 본문 JSON 형식 오류·없는 enum 값 등 → 500 대신 400. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return build(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(), List.of());
    }

    /** 쿼리·경로 파라미터 형식 오류(예: 없는 enum 값) → 400. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return build(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                List.of(new ErrorResponse.FieldError(ex.getName(), "FORMAT", "형식이 올바르지 않아요")));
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
