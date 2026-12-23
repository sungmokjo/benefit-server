package com.example.benefit.domain.faq.entity;

import com.example.benefit.faq.FaqCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OptimisticLock;

/**
 * 운영자가 관리하는 자주 묻는 질문(ADM-04). 공개 API(API-123)가 읽는 {@code faqs} 테이블을 같이 쓴다.
 * {@code FaqEntity}와 겹치는 컬럼은 Hibernate가 한 컬럼으로 보도록 이름을 똑같이 적는다.
 */
@Getter
@Entity
@Table(name = "faqs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminFaq {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private FaqCategory category;

    private String question;

    @Column(columnDefinition = "TEXT")
    private String answer;

    private boolean visible;

    /** 순서만 바꾼 것은 내용을 고친 것이 아니라 version을 올리지 않는다. */
    @OptimisticLock(excluded = true)
    @Column(name = "sort_order")
    private int sortOrder;

    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @Version
    @ColumnDefault("1")
    private long version = 1;

    public static AdminFaq create(FaqCategory category, String question, String answer, boolean visible, int sortOrder,
                                  OffsetDateTime now) {
        AdminFaq faq = new AdminFaq();
        faq.sortOrder = sortOrder;
        faq.createdAt = now;
        faq.edit(category, question, answer, visible, now);
        return faq;
    }

    public void edit(FaqCategory category, String question, String answer, boolean visible, OffsetDateTime now) {
        this.category = category;
        this.question = question;
        this.answer = answer;
        this.visible = visible;
        this.updatedAt = now;
    }

    public void moveTo(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}
