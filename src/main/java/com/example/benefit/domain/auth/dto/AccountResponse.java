package com.example.benefit.domain.auth.dto;

import com.example.benefit.domain.member.entity.MemberRole;

import java.time.OffsetDateTime;
import java.util.List;

/** API-112 */
public record AccountResponse(
        Long userId,
        String email,
        MemberRole role,
        List<SocialLinkResponse> socialLinks,
        OffsetDateTime createdAt
) {
}
