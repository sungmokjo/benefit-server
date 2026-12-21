package com.example.benefit.notification;

import com.example.benefit.common.enums.NewPolicyDigest;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 회원 알림 설정 엔티티 (NTF-02·03). 테이블 {@code notification_settings}, 회원당 한 행.
 * 행이 없으면 {@link #defaults(Long)} 값을 쓴다.
 */
@Entity
@Table(name = "notification_settings")
public class NotificationSettingEntity {

    @Id
    @Column(name = "member_id")
    private Long memberId;

    @Column(name = "push_enabled", nullable = false)
    private boolean pushEnabled;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled;

    @Column(name = "quiet_hours_enabled", nullable = false)
    private boolean quietHoursEnabled;

    @Column(name = "quiet_start", nullable = false)
    private LocalTime quietStart;

    @Column(name = "quiet_end", nullable = false)
    private LocalTime quietEnd;

    @Column(name = "deadline_alerts_enabled", nullable = false)
    private boolean deadlineAlertsEnabled;

    /** 마감 D-n 알림 시점. "7,3,1"처럼 쉼표로 저장한다. */
    @Column(name = "deadline_offsets", nullable = false, length = 20)
    private String deadlineOffsets;

    @Column(name = "document_reminder", nullable = false)
    private boolean documentReminder;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_policy_digest", nullable = false, length = 20)
    private NewPolicyDigest newPolicyDigest;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected NotificationSettingEntity() {
    }

    /** 기본값: 푸시 켬, 이메일 끔, 야간(21~08시) 제한, 마감 D-7·3·1, 서류 알림 켬, 신규 정책 하루 한 번. */
    public static NotificationSettingEntity defaults(Long memberId) {
        NotificationSettingEntity e = new NotificationSettingEntity();
        e.memberId = memberId;
        e.pushEnabled = true;
        e.emailEnabled = false;
        e.quietHoursEnabled = true;
        e.quietStart = LocalTime.of(21, 0);
        e.quietEnd = LocalTime.of(8, 0);
        e.deadlineAlertsEnabled = true;
        e.deadlineOffsets = "7,3,1";
        e.documentReminder = true;
        e.newPolicyDigest = NewPolicyDigest.DAILY;
        return e;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }

    /** PUT: 설정을 통째로 바꾼다. */
    public void replace(boolean pushEnabled, boolean emailEnabled,
                        boolean quietHoursEnabled, LocalTime quietStart, LocalTime quietEnd,
                        boolean deadlineAlertsEnabled, List<Integer> deadlineOffsets,
                        boolean documentReminder, NewPolicyDigest newPolicyDigest) {
        this.pushEnabled = pushEnabled;
        this.emailEnabled = emailEnabled;
        this.quietHoursEnabled = quietHoursEnabled;
        this.quietStart = quietStart;
        this.quietEnd = quietEnd;
        this.deadlineAlertsEnabled = deadlineAlertsEnabled;
        this.deadlineOffsets = deadlineOffsets.stream().map(String::valueOf).collect(Collectors.joining(","));
        this.documentReminder = documentReminder;
        this.newPolicyDigest = newPolicyDigest;
    }

    public Long getMemberId() {
        return memberId;
    }

    public boolean isPushEnabled() {
        return pushEnabled;
    }

    public boolean isEmailEnabled() {
        return emailEnabled;
    }

    public boolean isQuietHoursEnabled() {
        return quietHoursEnabled;
    }

    public LocalTime getQuietStart() {
        return quietStart;
    }

    public LocalTime getQuietEnd() {
        return quietEnd;
    }

    public boolean isDeadlineAlertsEnabled() {
        return deadlineAlertsEnabled;
    }

    public List<Integer> getDeadlineOffsets() {
        if (deadlineOffsets == null || deadlineOffsets.isBlank()) {
            return List.of();
        }
        return Arrays.stream(deadlineOffsets.split(",")).map(String::trim).map(Integer::valueOf).toList();
    }

    public boolean isDocumentReminder() {
        return documentReminder;
    }

    public NewPolicyDigest getNewPolicyDigest() {
        return newPolicyDigest;
    }
}
