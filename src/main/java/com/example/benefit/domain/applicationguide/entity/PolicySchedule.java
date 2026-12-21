package com.example.benefit.domain.applicationguide.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 정책 일정(서류 접수·발표 등). 수집본이라 읽기만 한다. */
@Getter
@Entity
@Table(name = "policy_schedules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicySchedule {

    @Id
    private Long id;

    private Long policyId;

    private String scheduleType;

    private String label;

    private LocalDateTime startAt;

    private LocalDateTime endAt;

    private String sourceUrl;

    private int sortOrder;
}
