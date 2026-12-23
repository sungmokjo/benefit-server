package com.example.benefit.domain.documentreview.entity;

import com.example.benefit.common.crypto.EncryptedTextConverter;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 서류 사전 검토(DOC-02). 원본 파일은 갖지 않고, 고유식별정보를 가린 텍스트와 결과만 expiresAt까지 보관한다.
 */
@Getter
@Entity
@Table(name = "document_reviews")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long memberId;
    private Long policyId;
    private Long documentIdHint;
    /** 목록에 보여줄 파일 이름(경로를 떼고 고유식별정보를 가린 값). 없으면 null. */
    private String fileName;
    @Enumerated(EnumType.STRING)
    private ReviewStatus status;
    private Long documentId;
    private BigDecimal documentConfidence;
    @Enumerated(EnumType.STRING)
    private DocumentReviewResult reviewResult;
    private boolean masked;
    /** 고유식별정보를 가린 텍스트(암호화해 저장). 같은 정책의 다른 서류와 성명이 같은지 볼 때 쓴다. */
    @Convert(converter = EncryptedTextConverter.class)
    @Column(columnDefinition = "MEDIUMTEXT")
    private String maskedText;
    private int retentionDays;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
    private LocalDateTime expiresAt;

    @ElementCollection
    @CollectionTable(name = "document_review_findings", joinColumns = @JoinColumn(name = "review_id"))
    @OrderColumn(name = "finding_order")
    private List<DocumentReviewFinding> findings = new ArrayList<>();

    /** 파일 이름 없이 접수한다. */
    public static DocumentReview submit(Long memberId, Long policyId, Long documentIdHint, int retentionDays,
                                        LocalDateTime now) {
        return submit(memberId, policyId, documentIdHint, null, retentionDays, now);
    }

    public static DocumentReview submit(Long memberId, Long policyId, Long documentIdHint, String fileName,
                                        int retentionDays, LocalDateTime now) {
        DocumentReview review = new DocumentReview();
        review.memberId = memberId;
        review.policyId = policyId;
        review.documentIdHint = documentIdHint;
        review.fileName = fileName;
        review.status = ReviewStatus.PROCESSING;
        review.retentionDays = retentionDays;
        review.createdAt = now;
        review.expiresAt = now.plusDays(retentionDays);
        return review;
    }

    /**
     * 검토를 마쳤다. 종류를 모르면(documentId가 null) 건강 정보 서류일 수도 있으니 글을 남기지 않는다.
     */
    public void complete(Long documentId, BigDecimal confidence, String maskedText, List<DocumentReviewFinding> findings,
                         LocalDateTime now) {
        this.status = ReviewStatus.DONE;
        this.documentId = documentId;
        this.documentConfidence = confidence;
        this.maskedText = maskedText;
        this.masked = true;
        this.findings.clear();
        this.findings.addAll(findings);
        this.reviewResult = DocumentReviewResult.worst(findings.stream().map(DocumentReviewFinding::reviewResult).toList());
        this.completedAt = now;
    }

    /** 글자를 읽지 못했다. 읽은 내용은 남기지 않는다. */
    public void requireRetake(LocalDateTime now) {
        this.status = ReviewStatus.RETAKE_REQUIRED;
        this.maskedText = null;
        this.completedAt = now;
    }

    /** 유형을 모른다. 가린 텍스트도 쓸 곳이 없으니 남기지 않는다. */
    public void requireTypeSelection(LocalDateTime now) {
        this.status = ReviewStatus.TYPE_SELECTION_REQUIRED;
        this.maskedText = null;
        this.completedAt = now;
    }

    public boolean isExpired(LocalDateTime now) {
        return !expiresAt.isAfter(now);
    }

    public List<DocumentReviewFinding> getFindings() {
        return List.copyOf(findings);
    }
}
