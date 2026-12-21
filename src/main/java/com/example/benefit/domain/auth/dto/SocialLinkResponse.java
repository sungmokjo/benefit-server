package com.example.benefit.domain.auth.dto;

import com.example.benefit.domain.member.entity.SocialProvider;

import java.time.OffsetDateTime;

/** API-112·113 */
public record SocialLinkResponse(SocialProvider provider, OffsetDateTime linkedAt) {
}
