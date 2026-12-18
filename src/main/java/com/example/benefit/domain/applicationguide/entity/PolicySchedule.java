package com.example.benefit.domain.applicationguide.entity;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("policy_schedules")
public record PolicySchedule(
        @Id Long id,
        Long policyId,
        String scheduleType,
        String label,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String sourceUrl,
        int sortOrder
) {
}
