package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * 알림함 기록 (NTF-01~03, API-054·055). 테이블 {@code notifications}.
 * 발송에 실패한 알림도 {@link NotificationDelivery#FAILED_INBOX_ONLY}로 남긴다.
 */
@Entity
@Table(name = "notifications")
public class NotificationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationType type;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 1000)
    private String body;

    /** 관련 정책. 묶음 알림이면 null. */
    @Column(name = "policy_id")
    private Long policyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationDelivery delivery;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected NotificationEntity() {
    }

    private NotificationEntity(Long memberId, NotificationType type, String title, String body, Long policyId,
                               NotificationDelivery delivery) {
        this.memberId = memberId;
        this.type = type;
        this.title = title;
        this.body = body;
        this.policyId = policyId;
        this.delivery = delivery;
    }

    public static NotificationEntity create(Long memberId, NotificationType type, String title, String body,
                                            Long policyId, NotificationDelivery delivery) {
        return new NotificationEntity(memberId, type, title, body, policyId, delivery);
    }

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public Long getPolicyId() {
        return policyId;
    }

    public NotificationDelivery getDelivery() {
        return delivery;
    }

    public OffsetDateTime getReadAt() {
        return readAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
