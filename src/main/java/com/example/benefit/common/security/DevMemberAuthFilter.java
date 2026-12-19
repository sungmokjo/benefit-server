package com.example.benefit.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 임시 인증 필터.
 * 인증 담당(API-001~009)의 JWT 필터가 붙기 전까지, 개발·테스트 중
 * {@code X-Member-Id} 헤더로 회원을 식별한다. 운영 전 JWT 검증 필터로 교체한다.
 *
 * <p>헤더 값만으로 임의 회원으로 인증되므로 절대 운영에 노출되면 안 된다.
 * {@code dev} 프로필에서만 빈으로 등록되고, 그 외 프로필에서는 존재하지 않는다.
 */
@Component
@Profile("dev")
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
