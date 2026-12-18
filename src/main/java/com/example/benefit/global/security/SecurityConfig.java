package com.example.benefit.global.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, SecurityErrorResponder errorResponder) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/admin/**").hasRole(ADMIN_EDITOR_ROLE)
                        .requestMatchers("/api/v1/me/**").hasRole(MemberAuthentication.ROLE)
                        .anyRequest().permitAll())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(errorResponder)
                        .accessDeniedHandler(errorResponder));
        return http.build();
    }
}
