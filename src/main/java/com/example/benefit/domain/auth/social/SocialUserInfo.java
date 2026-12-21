package com.example.benefit.domain.auth.social;

import com.example.benefit.domain.member.entity.SocialProvider;

/**
 * 소셜 서버에서 받아 온 사용자 정보. email·name은 제공자가 주지 않거나 사용자가 동의하지 않으면 null.
 */
public record SocialUserInfo(SocialProvider provider, String providerId, String email, String name) {
}
