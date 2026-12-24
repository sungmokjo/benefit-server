package com.example.benefit.application;

import com.example.benefit.common.enums.ApplicationStatus;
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

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 신청 이력 엔티티 (MY-01). 테이블 {@code applications}.
 * {@code policyName}은 정책 도메인에서 파생되는 값이라 저장하지 않는다(응답할 때 정책에서 읽는다).
 */
@Entity
@Table(name = "applications")
public class ApplicationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "policy_id", nullable = false)
    private Long policyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    @Column(name = "applied_at")
    private LocalDate appliedAt;

    @Column(columnDefinition = "TEXT")
    private String memo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected ApplicationEntity() {
    }

    private ApplicationEntity(Long memberId, Long policyId, ApplicationStatus status,
                             LocalDate appliedAt, String memo) {
        this.memberId = memberId;
        this.policyId = policyId;
        this.status = status;
        this.appliedAt = appliedAt;
        this.memo = memo;
    }

    public static ApplicationEntity create(Long memberId, Long policyId, ApplicationStatus status,
                                           LocalDate appliedAt, String memo) {
        return new ApplicationEntity(memberId, policyId, status, appliedAt, memo);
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

    /** PATCH: 전달된(비null) 필드만 반영한다. */
    public void applyPatch(ApplicationStatus status, LocalDate appliedAt, String memo) {
        if (status != null) {
            this.status = status;
        }
        if (appliedAt != null) {
            this.appliedAt = appliedAt;
        }
        if (memo != null) {
            this.memo = memo;
        }
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public Long getPolicyId() {
        return policyId;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public LocalDate getAppliedAt() {
        return appliedAt;
    }

    public String getMemo() {
        return memo;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
