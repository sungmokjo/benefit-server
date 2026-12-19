package com.example.benefit.global.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 토큰 발급·검증(ONB-01, ADM-03)은 아직 없다. 인증 필터가 붙으면 회원은 ROLE_MEMBER, 운영자는 ROLE_ADMIN_* 권한으로 들어온다.
 */
@Configuration
public class SecurityConfig {

    public static final String ADMIN_EDITOR_ROLE = "ADMIN_EDITOR";
    public static final String ADMIN_APPROVER_ROLE = "ADMIN_APPROVER";

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, SecurityErrorResponder errorResponder) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 2인 검수: 승인은 승인 권한만, 승인할 초안을 찾는 목록은 검수·승인 권한 모두
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/reference-values/*/approve")
                        .hasRole(ADMIN_APPROVER_ROLE)
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/reference-values")
                        .hasAnyRole(ADMIN_EDITOR_ROLE, ADMIN_APPROVER_ROLE)
                        .requestMatchers("/api/v1/admin/**").hasRole(ADMIN_EDITOR_ROLE)
                        .requestMatchers("/api/v1/me/**").hasRole(MemberAuthentication.ROLE)
                        .anyRequest().permitAll())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(errorResponder)
                        .accessDeniedHandler(errorResponder));
        return http.build();
    }
}
