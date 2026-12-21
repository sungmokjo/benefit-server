package com.example.benefit.received;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 실제 수령 혜택 엔티티 (MY-02). 테이블 {@code received_benefits}.
 * 정책과 연결 없이 직접 추가될 수 있어 {@code policyId}·{@code policyName}은 선택이다.
 */
@Entity
@Table(name = "received_benefits")
public class ReceivedBenefitEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "policy_id")
    private Long policyId;

    @Column(name = "policy_name")
    private String policyName;

    /** 원 단위 정수. */
    @Column(nullable = false)
    private Long amount;

    @Column(name = "received_at")
    private LocalDate receivedAt;

    @Column(columnDefinition = "TEXT")
    private String memo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected ReceivedBenefitEntity() {
    }

    private ReceivedBenefitEntity(Long memberId, Long policyId, String policyName,
                                  Long amount, LocalDate receivedAt, String memo) {
        this.memberId = memberId;
        this.policyId = policyId;
        this.policyName = policyName;
        this.amount = amount;
        this.receivedAt = receivedAt;
        this.memo = memo;
    }

    public static ReceivedBenefitEntity create(Long memberId, Long policyId, String policyName,
                                               Long amount, LocalDate receivedAt, String memo) {
        return new ReceivedBenefitEntity(memberId, policyId, policyName, amount, receivedAt, memo);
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
    public void applyPatch(Long amount, LocalDate receivedAt, String memo) {
        if (amount != null) {
            this.amount = amount;
        }
        if (receivedAt != null) {
            this.receivedAt = receivedAt;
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

    public String getPolicyName() {
        return policyName;
    }

    public Long getAmount() {
        return amount;
    }

    public LocalDate getReceivedAt() {
        return receivedAt;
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
