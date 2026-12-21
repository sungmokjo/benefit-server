package com.example.benefit.domain.auth.social;

import com.example.benefit.domain.member.entity.SocialProvider;

/**
 * 인가 코드를 서버에서 토큰으로 바꿔 사용자 정보를 받아 온다 (API-005·009·113).
 * 실패하면 {@code EXTERNAL_API_FAILED}(503)를 던진다.
 */
public interface SocialOAuthClient {

    SocialProvider provider();

    SocialUserInfo fetchUser(String authorizationCode, String redirectUri, String state);
}
