package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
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

import java.time.OffsetDateTime;

/**
 * 온보딩 단계 응답 (ONB-03). 테이블 {@code member_onboarding_answers}. 회원·단계당 한 행.
 * 응답은 암호화된 JSON 한 덩어리({@code answersEnc})로만 저장한다(민감정보 평문 금지).
 */
@Entity
@Table(name = "member_onboarding_answers",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_member_onboarding_answers_member_step",
                columnNames = {"member_id", "step"}))
public class MemberOnboardingAnswerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OnboardingStep step;

    @Column(name = "answers_enc", nullable = false, columnDefinition = "LONGTEXT")
    private String answersEnc;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected MemberOnboardingAnswerEntity() {
    }

    private MemberOnboardingAnswerEntity(Long memberId, OnboardingStep step, String answersEnc) {
        this.memberId = memberId;
        this.step = step;
        this.answersEnc = answersEnc;
    }

    public static MemberOnboardingAnswerEntity create(Long memberId, OnboardingStep step, String answersEnc) {
        return new MemberOnboardingAnswerEntity(memberId, step, answersEnc);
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

    /** 단계 응답을 통째로 교체한다(단계 단위 replace). */
    public void replaceAnswers(String answersEnc) {
        this.answersEnc = answersEnc;
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public OnboardingStep getStep() {
        return step;
    }

    public String getAnswersEnc() {
        return answersEnc;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
