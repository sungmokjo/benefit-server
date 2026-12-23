package com.example.benefit.common.security;

import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.ErrorResponse;
import com.example.benefit.common.error.TraceIds;
import com.example.benefit.domain.auth.jwt.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class SecurityErrorResponder implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final JsonMapper jsonMapper;

    /** 토큰이 만료됐으면 TOKEN_EXPIRED(클라이언트가 API-007로 재발급), 그 밖에는 UNAUTHORIZED. */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        Object error = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);
        write(response, error instanceof ErrorCode code ? code : ErrorCode.UNAUTHORIZED);
    }

    /** 운영자 API에 회원 토큰으로 오면 운영자로 로그인하지 않은 것이라 401, 운영자인데 권한이 모자라면 403(ADM 공통 규칙). */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        boolean memberOnAdminApi = request.getRequestURI().startsWith("/api/v1/admin/")
                && !OperatorAuthentication.isOperator(SecurityContextHolder.getContext().getAuthentication());
        write(response, memberOnAdminApi ? ErrorCode.UNAUTHORIZED : ErrorCode.FORBIDDEN);
    }

    private void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getOutputStream(), ErrorResponse.of(errorCode, errorCode.userMessage(), List.of(), TraceIds.next()));
    }
}
