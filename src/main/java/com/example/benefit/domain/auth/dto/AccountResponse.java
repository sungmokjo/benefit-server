package com.example.benefit.domain.auth.dto;

import com.example.benefit.domain.member.entity.MemberRole;
import com.example.benefit.domain.member.entity.SocialProvider;

import java.time.OffsetDateTime;

/** API-112 */
public record AccountResponse(
        Long userId,
        SocialProvider provider,
        String email,
        String name,
        MemberRole role,
        OffsetDateTime createdAt
) {
}
