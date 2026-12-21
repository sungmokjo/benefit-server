package com.example.benefit.favorite;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

/**
 * 관심 정책 엔티티 (NTF-01). 테이블 {@code favorites}, 회원·정책당 한 행.
 * 정책이 원천에서 사라져도 목록에 남기려고 policies에 FK를 걸지 않고 정책 이름을 함께 저장한다.
 */
@Entity
@Table(name = "favorites",
        uniqueConstraints = @UniqueConstraint(name = "uk_favorites_member_policy", columnNames = {"member_id", "policy_id"}))
public class FavoriteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "policy_id", nullable = false)
    private Long policyId;

    /** 저장할 때의 정책 이름. 정책이 사라졌을 때 표시용. */
    @Column(name = "policy_name", nullable = false, length = 300)
    private String policyName;

    /** 저장할 때의 정책 updated_at. 이보다 뒤에 바뀌면 '내용 변경'. */
    @Column(name = "policy_updated_at")
    private LocalDateTime policyUpdatedAt;

    @Column(name = "saved_at", nullable = false, updatable = false)
    private OffsetDateTime savedAt;

    protected FavoriteEntity() {
    }

    public static FavoriteEntity create(Long memberId, Long policyId, String policyName, LocalDateTime policyUpdatedAt) {
        FavoriteEntity e = new FavoriteEntity();
        e.memberId = memberId;
        e.policyId = policyId;
        e.policyName = policyName;
        e.policyUpdatedAt = policyUpdatedAt;
        return e;
    }

    @PrePersist
    void onCreate() {
        this.savedAt = OffsetDateTime.now();
    }

    /** 저장 후 정책 원문이 바뀌었는지. */
    public boolean isChangedSince(LocalDateTime currentPolicyUpdatedAt) {
        return policyUpdatedAt != null && currentPolicyUpdatedAt != null
                && currentPolicyUpdatedAt.isAfter(policyUpdatedAt);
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

    public LocalDateTime getPolicyUpdatedAt() {
        return policyUpdatedAt;
    }

    public OffsetDateTime getSavedAt() {
        return savedAt;
    }
}
