package com.example.benefit.domain.auth.event;

/**
 * 로그아웃 이벤트 (API-008). pushToken은 그 기기의 푸시 토큰(X-Push-Token 헤더, 없으면 null).
 */
public record MemberLoggedOutEvent(Long memberId, String pushToken) {
}
