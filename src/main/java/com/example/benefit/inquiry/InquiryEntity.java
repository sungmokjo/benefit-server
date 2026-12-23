package com.example.benefit.inquiry;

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
 * 1:1 문의 엔티티. 테이블 {@code inquiries}.
 * 답변은 운영자가 등록한다(운영 API는 명세에 없어 이후 추가).
 */
@Entity
@Table(name = "inquiries")
public class InquiryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private InquiryCategory category;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InquiryStatus status;

    /** 답변을 메일로도 받을 주소. 없으면 null(알림함으로만 알림). */
    @Column(name = "reply_email", length = 320)
    private String replyEmail;

    @Column(columnDefinition = "TEXT")
    private String answer;

    @Column(name = "answered_at")
    private OffsetDateTime answeredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected InquiryEntity() {
    }

    private InquiryEntity(Long memberId, InquiryCategory category, String title, String content, String replyEmail) {
        this.memberId = memberId;
        this.category = category;
        this.title = title;
        this.content = content;
        this.replyEmail = replyEmail;
        this.status = InquiryStatus.RECEIVED;
    }

    public static InquiryEntity create(Long memberId, InquiryCategory category, String title, String content) {
        return new InquiryEntity(memberId, category, title, content, null);
    }

    public static InquiryEntity create(Long memberId, InquiryCategory category, String title, String content,
                                       String replyEmail) {
        return new InquiryEntity(memberId, category, title, content, replyEmail);
    }

    public String getReplyEmail() {
        return replyEmail;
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

    /** 운영자 답변 등록. */
    public void answer(String answer) {
        this.answer = answer;
        this.status = InquiryStatus.ANSWERED;
        this.answeredAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public InquiryCategory getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public InquiryStatus getStatus() {
        return status;
    }

    public String getAnswer() {
        return answer;
    }

    public OffsetDateTime getAnsweredAt() {
        return answeredAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
