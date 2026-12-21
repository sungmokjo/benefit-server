package com.example.benefit.domain.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * 탈퇴 파기 로그 (API-026 처리 규칙). 개인정보는 남기지 않고 사용자 해시·일시·범위만 둔다.
 */
@Entity
@Table(name = "member_withdrawal_logs")
public class WithdrawalLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 소셜 식별자(provider:providerId)의 SHA-256. 원래 값을 되돌릴 수 없다. */
    @Column(name = "member_hash", nullable = false, length = 64)
    private String memberHash;

    @Column(name = "withdrawn_at", nullable = false)
    private OffsetDateTime withdrawnAt;

    /** 파기 범위 설명. */
    @Column(nullable = false, length = 500)
    private String scope;

    protected WithdrawalLog() {
    }

    public WithdrawalLog(String memberHash, OffsetDateTime withdrawnAt, String scope) {
        this.memberHash = memberHash;
        this.withdrawnAt = withdrawnAt;
        this.scope = scope;
    }

    public Long getId() {
        return id;
    }

    public String getMemberHash() {
        return memberHash;
    }

    public OffsetDateTime getWithdrawnAt() {
        return withdrawnAt;
    }

    public String getScope() {
        return scope;
    }
}
