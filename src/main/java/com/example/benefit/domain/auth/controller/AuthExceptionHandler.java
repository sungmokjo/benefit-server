package com.example.benefit.domain.auth.controller;

import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.ErrorResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.UUID;

/**
 * 인증 컨트롤러 전용 예외 처리. 본문 JSON을 읽을 수 없으면 500 대신 400 INVALID_INPUT.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = AuthExceptionHandler.class)
public class AuthExceptionHandler {

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        ErrorCode code = ErrorCode.INVALID_INPUT;
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return ResponseEntity.status(code.status())
                .body(ErrorResponse.of(code, code.userMessage(), List.of(), traceId));
    }
}
