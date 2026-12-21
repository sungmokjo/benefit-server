package com.example.benefit.domain.policy.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 정책 기본 정보. 이 서비스에서는 읽기만 한다. */
@Getter
@Entity
@Table(name = "policies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Policy {

    @Id
    private Long id;

    private String name;

    private String organization;

    private LocalDateTime applyStartAt;

    private LocalDateTime applyEndAt;

    private boolean applyAlwaysOpen;

    private String applyPeriodText;

    private String sourceUrl;
}
