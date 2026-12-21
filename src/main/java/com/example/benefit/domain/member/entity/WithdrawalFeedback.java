package com.example.benefit.domain.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * 탈퇴 이유 통계 (API-026). 회원 ID·해시를 남기지 않아 누가 남긴 이유인지 알 수 없다.
 * 파기 로그(member_withdrawal_logs)와도 연결하지 않는다.
 */
@Entity
@Table(name = "member_withdrawal_feedbacks")
public class WithdrawalFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private WithdrawalReason reason;

    /** 기타 입력(선택). */
    @Column(length = 200)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected WithdrawalFeedback() {
    }

    public WithdrawalFeedback(WithdrawalReason reason, String detail, OffsetDateTime createdAt) {
        this.reason = reason;
        this.detail = detail;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public WithdrawalReason getReason() {
        return reason;
    }

    public String getDetail() {
        return detail;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
