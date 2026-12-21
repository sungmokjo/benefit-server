package com.example.benefit.legal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 약관·정책 문서 엔티티. 테이블 {@code legal_documents}.
 * 개정하면 행을 덮어쓰지 않고 새 버전 행을 추가한다. 시행일({@code effectiveFrom})이 오늘 이전인 것 중
 * 가장 최근 버전이 현재 문서다.
 */
@Entity
@Table(name = "legal_documents", uniqueConstraints =
        @UniqueConstraint(name = "uk_legal_documents_type_version", columnNames = {"type", "version"}))
public class LegalDocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private LegalDocumentType type;

    /** 버전 표기(예: 2026-12-01). */
    @Column(nullable = false, length = 20)
    private String version;

    @Column(nullable = false, length = 100)
    private String title;

    /** 문서 전문. MySQL LONGTEXT. */
    @Lob
    @Column(nullable = false)
    private String content;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected LegalDocumentEntity() {
    }

    private LegalDocumentEntity(LegalDocumentType type, String version, String title, String content,
                                LocalDate effectiveFrom) {
        this.type = type;
        this.version = version;
        this.title = title;
        this.content = content;
        this.effectiveFrom = effectiveFrom;
    }

    public static LegalDocumentEntity create(LegalDocumentType type, String version, String title, String content,
                                             LocalDate effectiveFrom) {
        return new LegalDocumentEntity(type, version, title, content, effectiveFrom);
    }

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public LegalDocumentType getType() {
        return type;
    }

    public String getVersion() {
        return version;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }
}
