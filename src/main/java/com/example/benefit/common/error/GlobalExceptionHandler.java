package com.example.benefit.common.error;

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

/**
 * 전역 예외 처리 (명세 12장). 스택 트레이스·개인정보는 응답에 넣지 않고 traceId만 준다.
 */
@Slf4j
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
                .map(GlobalExceptionHandler::toFieldError)
                .toList();
        return build(ErrorCode.INVALID_INPUT, fieldErrors);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleInvalidParameter(HandlerMethodValidationException ex) {
        return build(ErrorCode.INVALID_INPUT, List.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return build(ErrorCode.INVALID_INPUT,
                List.of(new ErrorResponse.FieldError(ex.getName(), FieldErrorReason.FORMAT, "형식이 올바르지 않아요")));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex) {
        return build(ErrorCode.INVALID_INPUT,
                List.of(new ErrorResponse.FieldError(ex.getParameterName(), FieldErrorReason.REQUIRED, "필수 입력값이에요")));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
        return build(ErrorCode.FILE_TOO_LARGE, List.of());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex) {
        return build(ErrorCode.INVALID_INPUT,
                List.of(new ErrorResponse.FieldError(ex.getRequestPartName(), FieldErrorReason.REQUIRED, "필수 입력값이에요")));
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipart(MultipartException ex) {
        return build(ErrorCode.INVALID_INPUT, List.of());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex) {
        return build(ErrorCode.INVALID_INPUT, List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException ex) {
        return build(ErrorCode.NOT_FOUND, List.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return build(ErrorCode.METHOD_NOT_ALLOWED, List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        String traceId = TraceIds.next();
        log.error("Unhandled exception traceId={}", traceId, ex);
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.status())
                .body(ErrorResponse.of(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.userMessage(), List.of(), traceId));
    }

    private static ResponseEntity<ErrorResponse> build(ErrorCode code, List<ErrorResponse.FieldError> fieldErrors) {
        return build(code, code.userMessage(), fieldErrors);
    }

    private static ResponseEntity<ErrorResponse> build(ErrorCode code, String message, List<ErrorResponse.FieldError> fieldErrors) {
        String traceId = TraceIds.next();
        if (code.status().is5xxServerError()) {
            // 기준값 미등록 같은 운영 데이터 문제는 경보 대상이라 error로 남긴다.
            log.error("Request failed code={} traceId={}", code, traceId);
        } else {
            log.info("Request failed code={} traceId={}", code, traceId);
        }
        return ResponseEntity.status(code.status()).body(ErrorResponse.of(code, message, fieldErrors, traceId));
    }

    /** Bean Validation 제약 이름을 명세의 reason 값으로 바꾼다. */
    private static ErrorResponse.FieldError toFieldError(FieldError error) {
        String constraint = error.getCode() == null ? "" : error.getCode();
        return switch (constraint) {
            case "NotNull", "NotBlank", "NotEmpty" ->
                    new ErrorResponse.FieldError(error.getField(), FieldErrorReason.REQUIRED, "필수 입력값이에요");
            case "Min", "Max", "Size", "Positive", "PositiveOrZero" ->
                    new ErrorResponse.FieldError(error.getField(), FieldErrorReason.RANGE, "허용 범위를 벗어났어요");
            default -> new ErrorResponse.FieldError(error.getField(), FieldErrorReason.FORMAT, "형식이 올바르지 않아요");
        };
    }
}
