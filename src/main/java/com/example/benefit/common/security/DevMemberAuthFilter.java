package com.example.benefit.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 임시 인증 필터.
 * 인증 담당(API-001~009)의 JWT 필터가 붙기 전까지, 개발·테스트 중
 * {@code X-Member-Id} 헤더로 회원을 식별한다. 운영 전 JWT 검증 필터로 교체한다.
 */
public class DevMemberAuthFilter extends OncePerRequestFilter {

    private static final String HEADER = "X-Member-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String memberId = request.getHeader(HEADER);
        if (memberId != null && !memberId.isBlank()
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            var authentication = new UsernamePasswordAuthenticationToken(
                    memberId.trim(), null, AuthorityUtils.createAuthorityList("ROLE_MEMBER"));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }
        chain.doFilter(request, response);
    }
}
