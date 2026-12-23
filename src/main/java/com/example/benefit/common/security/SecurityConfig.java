package com.example.benefit.common.security;

import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.auth.jwt.JwtAuthenticationFilter;
import com.example.benefit.domain.auth.jwt.JwtProvider;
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
 * 공개 API는 토큰 없이, 회원 API(/api/v1/me/**)는 회원 권한(ROLE_MEMBER), 로그아웃·재인증은 인증 필수,
 * 운영 API(/api/v1/admin/**)는 운영자 권한(ROLE_ADMIN 또는 ROLE_ADMIN_EDITOR)이 필요하다.
 * Authorization: Bearer 토큰은 {@link JwtAuthenticationFilter}가 검증한다.
 * 개발 중 X-Member-Id 헤더 인증({@link DevMemberAuthFilter})은 benefit.auth.dev-header-enabled=true일 때만 켜진다.
 */
@Configuration
public class SecurityConfig {

    public static final String ADMIN_ROLE = "ADMIN";
    public static final String ADMIN_EDITOR_ROLE = "ADMIN_EDITOR";
    public static final String ADMIN_APPROVER_ROLE = "ADMIN_APPROVER";
    public static final String ADMIN_MANAGER_ROLE = "ADMIN_MANAGER";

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
                        // 운영 API. 2인 검수: 승인은 승인 권한만, 승인할 초안을 찾고 금액을 확인하는 조회는 검수·승인 권한 모두
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/reference-values/*/approve")
                        .hasAnyRole(ADMIN_ROLE, ADMIN_APPROVER_ROLE)
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/reference-values",
                                "/api/v1/admin/reference-values/*")
                        .hasAnyRole(ADMIN_ROLE, ADMIN_EDITOR_ROLE, ADMIN_APPROVER_ROLE)
                        // 공지·FAQ·배너는 관리자(MANAGER)도 볼 수 있다. 고치는 것과 1:1 문의는 편집자(EDITOR)만
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/notices/**", "/api/v1/admin/faqs/**",
                                "/api/v1/admin/banners/**")
                        .hasAnyRole(ADMIN_ROLE, ADMIN_EDITOR_ROLE, ADMIN_MANAGER_ROLE)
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
