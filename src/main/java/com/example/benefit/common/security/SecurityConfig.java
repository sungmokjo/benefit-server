package com.example.benefit.common.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 보안 설정 (명세 2장).
 * 공개 API는 토큰 없이, 회원 API(/api/v1/me/**)는 회원 권한(ROLE_MEMBER), 운영 API(/api/v1/admin/**)는 운영자 권한이 필요하다.
 * 토큰 발급·검증(API-001~009, ADM-03)이 붙으면 회원은 ROLE_MEMBER, 운영자는 ROLE_ADMIN_* 권한으로 들어온다.
 */
@Configuration
public class SecurityConfig {

    public static final String ADMIN_EDITOR_ROLE = "ADMIN_EDITOR";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, SecurityErrorResponder errorResponder) throws Exception {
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
                        .requestMatchers("/api/v1/admin/**").hasRole(ADMIN_EDITOR_ROLE)
                        // 회원 API
                        .requestMatchers("/api/v1/me/**").hasRole(MemberAuthentication.ROLE)
                        .anyRequest().permitAll())
                .addFilterBefore(new DevMemberAuthFilter(), UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errorResponder)
                        .accessDeniedHandler(errorResponder));
        return http.build();
    }
}
