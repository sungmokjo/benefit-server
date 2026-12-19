package com.example.benefit.global.error;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
        return respond(e.getErrorCode(), e.getFieldErrors());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleInvalidBody(MethodArgumentNotValidException e) {
        List<FieldErrorDetail> fieldErrors = e.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toDetail)
                .toList();
        return respond(ErrorCode.INVALID_INPUT, fieldErrors);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleInvalidParameter(HandlerMethodValidationException e) {
        return respond(ErrorCode.INVALID_INPUT, List.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return respond(ErrorCode.INVALID_INPUT,
                List.of(new FieldErrorDetail(e.getName(), FieldErrorDetail.FORMAT, "형식이 올바르지 않아요")));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException e) {
        return respond(ErrorCode.INVALID_INPUT,
                List.of(new FieldErrorDetail(e.getParameterName(), FieldErrorDetail.REQUIRED, "필수 입력값이에요")));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleUploadTooLarge(MaxUploadSizeExceededException e) {
        return respond(ErrorCode.FILE_TOO_LARGE, List.of());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException e) {
        return respond(ErrorCode.INVALID_INPUT,
                List.of(new FieldErrorDetail(e.getRequestPartName(), FieldErrorDetail.REQUIRED, "필수 입력값이에요")));
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipart(MultipartException e) {
        return respond(ErrorCode.INVALID_INPUT, List.of());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException e) {
        return respond(ErrorCode.INVALID_INPUT, List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException e) {
        return respond(ErrorCode.NOT_FOUND, List.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return respond(ErrorCode.METHOD_NOT_ALLOWED, List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        String traceId = TraceIds.next();
        log.error("Unhandled exception traceId={}", traceId, e);
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.getStatus())
                .body(ErrorResponse.of(ErrorCode.INTERNAL_ERROR, List.of(), traceId));
    }

    private static ResponseEntity<ErrorResponse> respond(ErrorCode errorCode, List<FieldErrorDetail> fieldErrors) {
        String traceId = TraceIds.next();
        if (errorCode.getStatus().is5xxServerError()) {
            // 기준값 미등록 같은 운영 데이터 문제는 경보 대상이라 error로 남긴다.
            log.error("Request failed code={} traceId={}", errorCode, traceId);
        } else {
            log.info("Request failed code={} traceId={}", errorCode, traceId);
        }
        return ResponseEntity.status(errorCode.getStatus())
                .body(ErrorResponse.of(errorCode, fieldErrors, traceId));
    }

    private static FieldErrorDetail toDetail(FieldError error) {
        String constraint = error.getCode() == null ? "" : error.getCode();
        return switch (constraint) {
            case "NotNull", "NotBlank", "NotEmpty" ->
                    new FieldErrorDetail(error.getField(), FieldErrorDetail.REQUIRED, "필수 입력값이에요");
            case "Min", "Max", "Size", "Positive", "PositiveOrZero" ->
                    new FieldErrorDetail(error.getField(), FieldErrorDetail.RANGE, "허용 범위를 벗어났어요");
            default -> new FieldErrorDetail(error.getField(), FieldErrorDetail.FORMAT, "형식이 올바르지 않아요");
        };
    }
}
