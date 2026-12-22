package com.example.benefit.common.audit;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 운영자 행위 감사 로그 한 줄. 쓰기만 하고 고치거나 지우지 않는다. */
@Getter
@Entity
@Table(name = "audit_logs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String actor;

    @Enumerated(EnumType.STRING)
    private AuditAction action;

    private String targetType;

    private String targetId;

    private String detail;

    private LocalDateTime createdAt;

    static AuditLog of(String actor, AuditAction action, String targetType, String targetId, String detail,
                       LocalDateTime createdAt) {
        AuditLog log = new AuditLog();
        log.actor = actor;
        log.action = action;
        log.targetType = targetType;
        log.targetId = targetId;
        log.detail = detail;
        log.createdAt = createdAt;
        return log;
    }
}
