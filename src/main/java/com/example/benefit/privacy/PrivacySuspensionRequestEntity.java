package com.example.benefit.privacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * 개인정보 처리 정지 요청 (PRF-02, 개인정보보호법 제37조). 테이블 {@code privacy_suspension_requests}.
 * 회원이 요청하면 운영자가 확인해 처리하고 결과를 남긴다. 처리 기한은 접수 후 10일.
 */
@Entity
@Table(name = "privacy_suspension_requests")
public class PrivacySuspensionRequestEntity {

    /** 처리 기한: 접수 후 10일(개인정보보호법 시행령). */
    public static final int DUE_DAYS = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    /** 정지를 원하는 처리와 이유. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SuspensionRequestStatus status;

    /** 처리 결과 안내(완료·거절 사유). */
    @Column(name = "result_message", columnDefinition = "TEXT")
    private String resultMessage;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    /** 회원이 처리를 다시 켠 시각. 완료했는데 null이면 정지 중이다. */
    @Column(name = "resumed_at")
    private OffsetDateTime resumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PrivacySuspensionRequestEntity() {
    }

    private PrivacySuspensionRequestEntity(Long memberId, String content) {
        this.memberId = memberId;
        this.content = content;
        this.status = SuspensionRequestStatus.RECEIVED;
    }

    public static PrivacySuspensionRequestEntity create(Long memberId, String content) {
        return new PrivacySuspensionRequestEntity(memberId, content);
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

    /** 운영자 처리(완료 또는 거절). */
    public void process(SuspensionRequestStatus result, String resultMessage) {
        this.status = result;
        this.resultMessage = resultMessage;
        this.processedAt = OffsetDateTime.now();
    }

    /** 회원이 정지된 처리를 다시 켠다. */
    public void resume() {
        this.resumedAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public String getContent() {
        return content;
    }

    public SuspensionRequestStatus getStatus() {
        return status;
    }

    public String getResultMessage() {
        return resultMessage;
    }

    public OffsetDateTime getProcessedAt() {
        return processedAt;
    }

    public OffsetDateTime getResumedAt() {
        return resumedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getDueAt() {
        return createdAt == null ? null : createdAt.plusDays(DUE_DAYS);
    }
}
