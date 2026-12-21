package com.example.benefit.domain.auth.jwt;

import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.member.entity.MemberRole;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Authorization: Bearer {Access 토큰}을 검증해 SecurityContext에 회원을 넣는다.
 * principal(name)은 회원 ID 문자열이라 {@code CurrentMember.id()}로 꺼낼 수 있다.
 * <p>
 * 토큰이 만료되거나 잘못됐으면 인증 없이 넘기고 사유만 요청 속성에 남긴다.
 * 회원 API면 SecurityConfig의 entry point가 그 사유로 401 TOKEN_EXPIRED / UNAUTHORIZED를 준다.
 * <p>
 * 빈으로 등록하지 않는다(서블릿 필터로 한 번 더 걸리지 않도록 SecurityConfig에서 직접 생성).
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String AUTH_ERROR_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".error";
    private static final String BEARER = "Bearer ";

    private final JwtProvider jwtProvider;

    public JwtAuthenticationFilter(JwtProvider jwtProvider) {
        this.jwtProvider = jwtProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            String token = header.substring(BEARER.length()).trim();
            try {
                JwtProvider.AccessClaims claims = jwtProvider.parseAccessToken(token);
                var authorities = claims.role() == MemberRole.ADMIN
                        ? AuthorityUtils.createAuthorityList("ROLE_MEMBER", "ROLE_ADMIN")
                        : AuthorityUtils.createAuthorityList("ROLE_MEMBER");
                var authentication = new UsernamePasswordAuthenticationToken(
                        String.valueOf(claims.memberId()), null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtProvider.InvalidJwtException e) {
                SecurityContextHolder.clearContext();
                request.setAttribute(AUTH_ERROR_ATTRIBUTE,
                        e.isExpired() ? ErrorCode.TOKEN_EXPIRED : ErrorCode.UNAUTHORIZED);
            }
        }
        chain.doFilter(request, response);
    }
}
