package com.example.benefit.privacy.export;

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
import jakarta.persistence.UniqueConstraint;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 개인정보 내보내기 요청 (API-023·024, PRF-02). 테이블 {@code privacy_exports}.
 * 파일 내용은 암호화해서 저장하고, 다운로드 링크 토큰은 해시만 저장한다(1회용 — 쓰면 지운다).
 */
@Entity
@Table(name = "privacy_exports",
        uniqueConstraints = @UniqueConstraint(name = "uk_privacy_exports_member_idempotency",
                columnNames = {"member_id", "idempotency_key"}))
public class PrivacyExportEntity {

    /** 파일이 준비된 뒤 다운로드할 수 있는 기간. */
    public static final Duration VALID_FOR = Duration.ofHours(24);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ExportFormat format;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExportStatus status;

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    /** 파일 내용 암호문. 준비 전·기한 지난 뒤에는 null. */
    @Column(name = "content_enc", columnDefinition = "LONGTEXT")
    private String contentEnc;

    /** 현재 유효한 다운로드 토큰의 SHA-256(hex). 발급 전·사용 후에는 null. */
    @Column(name = "download_token_hash", length = 64)
    private String downloadTokenHash;

    @Column(name = "ready_at")
    private OffsetDateTime readyAt;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PrivacyExportEntity() {
    }

    public static PrivacyExportEntity request(Long memberId, ExportFormat format, String idempotencyKey) {
        PrivacyExportEntity e = new PrivacyExportEntity();
        e.memberId = memberId;
        e.format = format;
        e.idempotencyKey = idempotencyKey;
        e.status = ExportStatus.PROCESSING;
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

    public void markReady(String contentEnc, OffsetDateTime now) {
        this.contentEnc = contentEnc;
        this.status = ExportStatus.READY;
        this.readyAt = now;
        this.expiresAt = now.plus(VALID_FOR);
    }

    public void markFailed() {
        this.status = ExportStatus.FAILED;
        this.contentEnc = null;
    }

    public boolean isExpired(OffsetDateTime now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    /** 기한이 지나면 파일과 토큰을 지운다. */
    public void purge() {
        this.contentEnc = null;
        this.downloadTokenHash = null;
    }

    public void issueToken(String tokenHash) {
        this.downloadTokenHash = tokenHash;
    }

    public void consumeToken() {
        this.downloadTokenHash = null;
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public ExportFormat getFormat() {
        return format;
    }

    public ExportStatus getStatus() {
        return status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getContentEnc() {
        return contentEnc;
    }

    public String getDownloadTokenHash() {
        return downloadTokenHash;
    }

    public OffsetDateTime getReadyAt() {
        return readyAt;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
