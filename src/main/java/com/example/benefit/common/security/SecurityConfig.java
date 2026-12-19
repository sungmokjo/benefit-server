package com.example.benefit.common.security;

import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.List;
import java.util.UUID;

/**
 * 보안 설정 (명세 2장).
 * 공개 API는 토큰 없이, 회원 API(/api/v1/me/**)는 인증 필수.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper objectMapper,
                                           ObjectProvider<DevMemberAuthFilter> devMemberAuthFilter) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 공개 API
                        .requestMatchers(
                                "/api/v1/onboarding/questions",
                                "/api/v1/codes/**"
                        ).permitAll()
                        // 회원 API
                        .requestMatchers("/api/v1/me/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> write(res, objectMapper, ErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, ex) -> write(res, objectMapper, ErrorCode.FORBIDDEN)));

        // dev 프로필에서만 등록되는 임시 헤더 인증 필터. 운영(비-dev)에는 빈이 없어 추가되지 않는다.
        DevMemberAuthFilter devFilter = devMemberAuthFilter.getIfAvailable();
        if (devFilter != null) {
            http.addFilterBefore(devFilter, UsernamePasswordAuthenticationFilter.class);
        }
        return http.build();
    }

    private void write(jakarta.servlet.http.HttpServletResponse res, ObjectMapper mapper, ErrorCode code)
            throws java.io.IOException {
        res.setStatus(code.status().value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        ErrorResponse body = ErrorResponse.of(code, code.userMessage(), List.of(), traceId);
        mapper.writeValue(res.getWriter(), body);
    }
}
