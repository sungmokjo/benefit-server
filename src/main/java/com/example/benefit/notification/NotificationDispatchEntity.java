package com.example.benefit.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;

/**
 * 주기 작업이 만든 알림 기록 (중복 방지용). 테이블 {@code notification_dispatches}.
 * dedupeKey 예: DEADLINE:1024:2027-01-07:7, POLICY_CHANGED:1024:2026-12-20T10:00
 */
@Entity
@Table(name = "notification_dispatches",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_dispatches_member_key",
                columnNames = {"member_id", "dedupe_key"}))
public class NotificationDispatchEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "dedupe_key", nullable = false, length = 150)
    private String dedupeKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected NotificationDispatchEntity() {
    }

    public static NotificationDispatchEntity of(Long memberId, String dedupeKey) {
        NotificationDispatchEntity e = new NotificationDispatchEntity();
        e.memberId = memberId;
        e.dedupeKey = dedupeKey;
        return e;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now();
    }

    public Long getMemberId() {
        return memberId;
    }

    public String getDedupeKey() {
        return dedupeKey;
    }
}
