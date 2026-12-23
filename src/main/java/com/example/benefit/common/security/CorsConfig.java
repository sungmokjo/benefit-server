package com.example.benefit.common.security;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * 프론트엔드가 다른 주소(Vercel)에 배포돼 있어, 정해 둔 주소에서 온 브라우저 요청만 허용한다.
 * 이 빈이 있으면 Spring Security가 인증보다 먼저 CORS를 처리해, 사전 요청(OPTIONS)이 401로 막히지 않는다.
 * 다른 주소의 요청은 거절하지 않고 허용 헤더만 붙이지 않는다(막는 일은 브라우저가 한다). 거절하면 개발 서버 프록시나 이 서버의 Swagger처럼
 * 브라우저가 CORS로 다루지 않는 요청까지 403이 된다.
 * 쿠키는 허용하지 않는다. Refresh 쿠키가 SameSite=Strict라 다른 사이트에서는 어차피 오지 않는다.
 */
@Configuration
class CorsConfig {

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.allowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("*"));
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource() {
            @Override
            public CorsConfiguration getCorsConfiguration(HttpServletRequest request) {
                boolean allowed = cors.checkOrigin(request.getHeader(HttpHeaders.ORIGIN)) != null;
                return allowed ? super.getCorsConfiguration(request) : null;
            }
        };
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
