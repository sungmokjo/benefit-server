package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.Segment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * 온보딩 진행 헤더 (ONB-03). 테이블 {@code member_onboardings}. 회원당 한 행.
 * 세그먼트(SEG-01)는 미구현이라 당분간 null이다.
 */
@Entity
@Table(name = "member_onboardings")
public class MemberOnboardingEntity {

    @Id
    @Column(name = "member_id")
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OnboardingStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Segment segment;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected MemberOnboardingEntity() {
    }

    private MemberOnboardingEntity(Long memberId) {
        this.memberId = memberId;
        this.status = OnboardingStatus.NOT_STARTED;
    }

    public static MemberOnboardingEntity create(Long memberId) {
        return new MemberOnboardingEntity(memberId);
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

    /** 완료가 아니면 진행 중으로 올린다. 완료 상태는 유지한다. */
    public void markInProgress() {
        if (this.status != OnboardingStatus.COMPLETED) {
            this.status = OnboardingStatus.IN_PROGRESS;
        }
    }

    /** 완료로 바꾼다. 완료 시각은 최초 1회만 기록한다. */
    public void markCompleted() {
        this.status = OnboardingStatus.COMPLETED;
        if (this.completedAt == null) {
            this.completedAt = OffsetDateTime.now();
        }
    }

    public Long getMemberId() {
        return memberId;
    }

    public OnboardingStatus getStatus() {
        return status;
    }

    public Segment getSegment() {
        return segment;
    }

    public OffsetDateTime getCompletedAt() {
        return completedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
