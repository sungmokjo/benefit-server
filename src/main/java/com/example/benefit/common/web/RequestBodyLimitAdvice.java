package com.example.benefit.common.web;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

/**
 * {@code @RequestBody}로 받는 본문(JSON)의 크기를 제한한다. JSON은 객체로 바꾸면 메모리를 몇십 배로 쓰는데, 앞단(nginx)은
 * 파일 업로드에 맞춰 11MB까지 보내 준다. 파일 업로드(multipart)는 여기에 걸리지 않고 따로 제한한다.
 */
@ControllerAdvice
class RequestBodyLimitAdvice extends RequestBodyAdviceAdapter {

    static final int MAX_BYTES = 1024 * 1024;

    @Override
    public boolean supports(MethodParameter parameter, Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage message, MethodParameter parameter, Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
        if (message.getHeaders().getContentLength() > MAX_BYTES) {
            throw new ApiException(ErrorCode.REQUEST_TOO_LARGE);
        }
        // 크기를 알리지 않고 나눠 보내는 요청(chunked)도 있어 읽으면서 다시 확인한다
        byte[] body = message.getBody().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) {
            throw new ApiException(ErrorCode.REQUEST_TOO_LARGE);
        }
        return new ReadBody(new ByteArrayInputStream(body), message.getHeaders());
    }

    private record ReadBody(InputStream getBody, HttpHeaders getHeaders) implements HttpInputMessage {
    }
}
