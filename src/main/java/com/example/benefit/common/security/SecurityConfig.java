package com.example.benefit.common.security;

import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.auth.jwt.JwtAuthenticationFilter;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 보안 설정 (명세 2장).
 * 공개 API는 토큰 없이, 회원 API(/api/v1/me/**)는 회원 권한(ROLE_MEMBER), 로그아웃·재인증은 인증 필수,
 * 운영 API(/api/v1/admin/**)는 운영자 권한(ROLE_ADMIN 또는 ROLE_ADMIN_EDITOR)이 필요하다.
 * Authorization: Bearer 토큰은 {@link JwtAuthenticationFilter}가 검증한다.
 * 개발 중 X-Member-Id 헤더 인증({@link DevMemberAuthFilter})은 benefit.auth.dev-header-enabled=true일 때만 켜진다.
 */
@Configuration
public class SecurityConfig {

    public static final String ADMIN_ROLE = "ADMIN";
    public static final String ADMIN_EDITOR_ROLE = "ADMIN_EDITOR";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, SecurityErrorResponder errorResponder,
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
                        // 운영 API
                        .requestMatchers("/api/v1/admin/**").hasAnyRole(ADMIN_ROLE, ADMIN_EDITOR_ROLE)
                        // 회원 API
                        .requestMatchers("/api/v1/auth/logout", "/api/v1/auth/reauthenticate").authenticated()
                        .requestMatchers("/api/v1/me/**").hasRole(MemberAuthentication.ROLE)
                        .anyRequest().permitAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errorResponder)
                        .accessDeniedHandler(errorResponder));
        if (authProperties.devHeaderEnabled()) {
            http.addFilterAfter(new DevMemberAuthFilter(), JwtAuthenticationFilter.class);
        }
        return http.build();
    }
}
