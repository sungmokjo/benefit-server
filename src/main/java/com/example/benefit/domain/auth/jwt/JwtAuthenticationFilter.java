package com.example.benefit.domain.auth.jwt;

import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.member.entity.MemberRole;
import com.example.benefit.domain.member.entity.MemberStatus;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.service.WithdrawnMemberSweeper;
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
 * 탈퇴한 회원의 토큰도 잘못된 토큰으로 본다. 토큰은 탈퇴한 뒤에도 유효 시간(15분)이 남아 있어서, 그대로 받으면
 * 이미 파기한 회원의 데이터가 다시 저장되고 지울 기회가 없다. 확인한 뒤에 탈퇴한 요청이 남긴 것은
 * {@link WithdrawnMemberSweeper}가 요청이 끝날 때 지운다.
 * <p>
 * 빈으로 등록하지 않는다(서블릿 필터로 한 번 더 걸리지 않도록 SecurityConfig에서 직접 생성).
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String AUTH_ERROR_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".error";
    private static final String BEARER = "Bearer ";

    private final JwtProvider jwtProvider;
    private final MemberRepository memberRepository;
    private final WithdrawnMemberSweeper sweeper;

    public JwtAuthenticationFilter(JwtProvider jwtProvider, MemberRepository memberRepository,
                                   WithdrawnMemberSweeper sweeper) {
        this.jwtProvider = jwtProvider;
        this.memberRepository = memberRepository;
        this.sweeper = sweeper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Long memberId = null;
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            String token = header.substring(BEARER.length()).trim();
            try {
                JwtProvider.AccessClaims claims = jwtProvider.parseAccessToken(token);
                if (!memberRepository.existsByIdAndStatus(claims.memberId(), MemberStatus.ACTIVE)) {
                    throw new JwtProvider.InvalidJwtException(false);
                }
                var authorities = claims.role() == MemberRole.ADMIN
                        ? AuthorityUtils.createAuthorityList("ROLE_MEMBER", "ROLE_ADMIN")
                        : AuthorityUtils.createAuthorityList("ROLE_MEMBER");
                var authentication = new UsernamePasswordAuthenticationToken(
                        String.valueOf(claims.memberId()), null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
                memberId = claims.memberId();
            } catch (JwtProvider.InvalidJwtException e) {
                SecurityContextHolder.clearContext();
                request.setAttribute(AUTH_ERROR_ATTRIBUTE,
                        e.isExpired() ? ErrorCode.TOKEN_EXPIRED : ErrorCode.UNAUTHORIZED);
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            if (memberId != null) {
                sweeper.sweepIfWithdrawn(memberId);
            }
        }
    }
}
