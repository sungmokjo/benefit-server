package com.example.benefit.common.web;

import com.example.benefit.common.security.CurrentMember;
import java.time.Duration;
import org.springframework.core.MethodParameter;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * {@link BrowserCache}가 붙은 API의 성공 응답에 Cache-Control을 붙인다. 오류 응답은 오류 처리 메서드가 만들어 여기에 걸리지 않는다.
 * 중간 서버(CDN)가 여러 사람에게 나눠 주지 않게 언제나 private으로 둔다.
 */
@ControllerAdvice
class BrowserCacheAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return returnType.hasMethodAnnotation(BrowserCache.class);
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        BrowserCache cache = returnType.getMethodAnnotation(BrowserCache.class);
        if (cache.variesByMember()) {
            if (CurrentMember.idOrNull() != null) {
                return body;
            }
            // 로그인한 뒤에는 로그인 전에 기억한 응답을 쓰지 않게 한다
            response.getHeaders().add(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION);
        }
        response.getHeaders().setCacheControl(CacheControl.maxAge(Duration.ofSeconds(cache.seconds())).cachePrivate());
        return body;
    }
}
