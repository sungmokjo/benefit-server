package com.example.benefit.domain.policy.entity;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("policies")
public record Policy(
        @Id Long id,
        String name,
        String organization,
        LocalDateTime applyStartAt,
        LocalDateTime applyEndAt,
        boolean applyAlwaysOpen,
        String applyPeriodText,
        String sourceUrl
) {
}
