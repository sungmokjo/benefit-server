package com.example.benefit.followup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/**
 * 보완 질문 응답 기록 (ONB-04). 테이블 {@code member_followup_answers}. 회원·필드당 한 행.
 * 30일 재질문 억제와 '모름' 재노출 방지에 쓴다. 실제 값은 프로필에 저장하고 여기엔 남기지 않는다.
 */
@Entity
@Table(name = "member_followup_answers",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_member_followup_answers_member_field",
                columnNames = {"member_id", "field"}))
public class MemberFollowUpAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 60)
    private String field;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FollowUpResolution resolution;

    @Column(name = "answered_at", nullable = false)
    private LocalDateTime answeredAt;

    protected MemberFollowUpAnswer() {
    }

    private MemberFollowUpAnswer(Long memberId, String field, FollowUpResolution resolution, LocalDateTime answeredAt) {
        this.memberId = memberId;
        this.field = field;
        this.resolution = resolution;
        this.answeredAt = answeredAt;
    }

    public static MemberFollowUpAnswer of(Long memberId, String field, FollowUpResolution resolution,
                                          LocalDateTime answeredAt) {
        return new MemberFollowUpAnswer(memberId, field, resolution, answeredAt);
    }

    /** 같은 필드에 다시 답하면 처리 구분·시각을 갱신한다(멱등 upsert). */
    public void record(FollowUpResolution resolution, LocalDateTime answeredAt) {
        this.resolution = resolution;
        this.answeredAt = answeredAt;
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public String getField() {
        return field;
    }

    public FollowUpResolution getResolution() {
        return resolution;
    }

    public LocalDateTime getAnsweredAt() {
        return answeredAt;
    }
}
