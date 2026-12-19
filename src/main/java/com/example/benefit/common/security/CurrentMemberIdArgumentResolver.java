package com.example.benefit.common.security;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

public class CurrentMemberIdArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentMemberId.class)
                && Long.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Long memberId = MemberAuthentication.memberIdOf(SecurityContextHolder.getContext().getAuthentication());
        CurrentMemberId annotation = parameter.getParameterAnnotation(CurrentMemberId.class);
        if (memberId == null && annotation != null && annotation.required()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        return memberId;
    }
}
