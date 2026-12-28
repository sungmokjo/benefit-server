package com.example.benefit.common.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 이 조회 API의 응답을 브라우저가 잠깐 기억해도 된다. 그동안 같은 화면에 다시 들어오면 서버를 부르지 않고 바로 뜬다.
 * 붙이지 않은 API와 오류 응답은 지금처럼 기억하지 않는다(Spring Security 기본값 no-store).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface BrowserCache {

    /** 기억하는 시간(초). 내용을 고쳐도 이만큼은 전 내용이 보일 수 있다. */
    int seconds();

    /** 로그인하면 내 판정·관심 여부가 함께 담기는 API면 true. 로그인하지 않은 응답만 기억하게 한다. */
    boolean variesByMember() default false;
}
