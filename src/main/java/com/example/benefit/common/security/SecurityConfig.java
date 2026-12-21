package com.example.benefit.common.security;

import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.ErrorResponse;
import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.auth.jwt.JwtAuthenticationFilter;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 보안 설정 (명세 2장).
 * 공개 API는 토큰 없이, 회원 API(/api/v1/me/**, 로그아웃·재인증)는 인증 필수.
 * Authorization: Bearer 토큰은 {@link JwtAuthenticationFilter}가 검증한다.
 * 개발 중 X-Member-Id 헤더 인증({@link DevMemberAuthFilter})은 benefit.auth.dev-header-enabled=true일 때만 켜진다.
 */
@Configuration
public class SecurityConfig {

    public static final String ADMIN_EDITOR_ROLE = "ADMIN_EDITOR";
    public static final String ADMIN_APPROVER_ROLE = "ADMIN_APPROVER";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JsonMapper jsonMapper,
                                           JwtProvider jwtProvider, AuthProperties authProperties) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 공개 API
                        .requestMatchers(
                                "/api/v1/onboarding/questions",
                                "/api/v1/codes/**"
                        ).permitAll()
                        // 운영 API. 2인 검수: 승인은 승인 권한만, 승인할 초안을 찾는 목록은 검수·승인 권한 모두
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/reference-values/*/approve")
                        .hasRole(ADMIN_APPROVER_ROLE)
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/reference-values")
                        .hasAnyRole(ADMIN_EDITOR_ROLE, ADMIN_APPROVER_ROLE)
                        .requestMatchers("/api/v1/admin/**").hasRole(ADMIN_EDITOR_ROLE)
                        // 회원 API
                        .requestMatchers("/api/v1/auth/logout", "/api/v1/auth/reauthenticate").authenticated()
                        .requestMatchers("/api/v1/me/**").authenticated()
                        // 운영 API: 로그인 응답 role=ADMIN인 회원만
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().permitAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> write(res, jsonMapper, authErrorOf(req)))
                        .accessDeniedHandler((req, res, ex) -> write(res, jsonMapper, ErrorCode.FORBIDDEN)));
        if (authProperties.devHeaderEnabled()) {
            http.addFilterAfter(new DevMemberAuthFilter(), JwtAuthenticationFilter.class);
        }
        return http.build();
    }

    /** 토큰이 만료됐으면 TOKEN_EXPIRED(클라이언트가 API-007로 재발급), 그 밖에는 UNAUTHORIZED. */
    private static ErrorCode authErrorOf(jakarta.servlet.http.HttpServletRequest request) {
        Object error = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);
        return error instanceof ErrorCode code ? code : ErrorCode.UNAUTHORIZED;
    }

    private void write(jakarta.servlet.http.HttpServletResponse res, JsonMapper mapper, ErrorCode code)
            throws java.io.IOException {
        res.setStatus(code.status().value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        ErrorResponse body = ErrorResponse.of(code, code.userMessage(), List.of(), traceId);
        mapper.writeValue(res.getWriter(), body);
    }
}
