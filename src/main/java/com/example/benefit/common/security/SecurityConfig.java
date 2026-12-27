package com.example.benefit.common.security;

import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.auth.jwt.JwtAuthenticationFilter;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.service.WithdrawnMemberSweeper;
import jakarta.servlet.DispatcherType;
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
 * 공개 API({@link #PUBLIC_GET_APIS}, {@link #PUBLIC_POST_APIS})만 토큰 없이 부를 수 있고, 나머지는 모두 로그인해야 한다.
 * 회원 API(/api/v1/me/**)는 회원 권한(ROLE_MEMBER), 운영 API(/api/v1/admin/**)는 운영자 권한(ROLE_ADMIN 또는
 * ROLE_ADMIN_EDITOR)이 필요하다.
 * Authorization: Bearer 토큰은 {@link JwtAuthenticationFilter}가 검증한다.
 * 개발 중 X-Member-Id 헤더 인증({@link DevMemberAuthFilter})은 benefit.auth.dev-header-enabled=true일 때만 켜진다.
 */
@Configuration
public class SecurityConfig {

    public static final String ADMIN_ROLE = "ADMIN";
    public static final String ADMIN_EDITOR_ROLE = "ADMIN_EDITOR";
    public static final String ADMIN_APPROVER_ROLE = "ADMIN_APPROVER";
    public static final String ADMIN_MANAGER_ROLE = "ADMIN_MANAGER";

    /** 로그인 없이 볼 수 있는 조회 API. 새 공개 API는 여기에 더해야 열리고, 더하지 않으면 401이다. */
    static final String[] PUBLIC_GET_APIS = {
            "/api/v1/home",
            "/api/v1/banners",
            "/api/v1/notices",
            "/api/v1/notices/*",
            "/api/v1/faqs",
            "/api/v1/terms",
            "/api/v1/legal-documents/*",
            "/api/v1/legal-documents/*/versions",
            "/api/v1/codes/regions",
            "/api/v1/codes/policy-filters",
            "/api/v1/onboarding/questions",
            "/api/v1/policies",
            "/api/v1/policies/*",
            "/api/v1/policies/*/ai-summary",
            "/api/v1/policies/*/application-guide",
            "/api/v1/policies/*/documents",
            "/api/v1/policies/*/glossary",
            "/api/v1/segments/*/policies",
            "/api/v1/reference-values/median-income",
            // 공지 첨부·배너 이미지. 아직 공개하지 않은 파일은 서비스가 운영자에게만 준다
            "/api/v1/files/*",
            // 로그인 대신 주소에 든 내려받기 토큰으로 확인한다
            "/api/v1/privacy/exports/*/download"
    };

    /** 로그인하기 전에 부르는 로그인·가입·토큰 재발급과, 입력값을 저장하지 않는 소득 계산. */
    static final String[] PUBLIC_POST_APIS = {
            "/api/v1/auth/social/*",
            "/api/v1/auth/token/refresh",
            "/api/v1/income/ratio"
    };

    /** API 문서(SWAGGER_ENABLED=false면 없다)와 도커 헬스체크. */
    private static final String[] PUBLIC_PAGES = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/actuator/health"
    };

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, SecurityErrorResponder errorResponder,
                                           JwtProvider jwtProvider, MemberRepository memberRepository,
                                           WithdrawnMemberSweeper withdrawnMemberSweeper,
                                           AuthProperties authProperties) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 처리하다 난 오류를 응답으로 바꾸는 내부 이동. 막으면 400·500이 모두 401로 바뀐다
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET_APIS).permitAll()
                        .requestMatchers(HttpMethod.HEAD, PUBLIC_GET_APIS).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST_APIS).permitAll()
                        .requestMatchers(PUBLIC_PAGES).permitAll()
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
                        .requestMatchers("/api/v1/me/**").hasRole(MemberAuthentication.ROLE)
                        // 나머지(로그아웃·재인증, 위에 적지 않은 새 API, 없는 주소)
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider, memberRepository, withdrawnMemberSweeper),
                        UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errorResponder)
                        .accessDeniedHandler(errorResponder));
        if (authProperties.devHeaderEnabled()) {
            http.addFilterAfter(new DevMemberAuthFilter(), JwtAuthenticationFilter.class);
        }
        return http.build();
    }
}
