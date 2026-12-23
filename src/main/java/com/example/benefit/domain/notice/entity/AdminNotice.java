package com.example.benefit.domain.notice.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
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
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

/**
 * 운영자가 관리하는 공지(ADM-04). 공개 API(API-120·121)가 읽는 {@code notices} 테이블을 같이 쓴다.
 * 공개 API는 {@code published_at}이 지난 공지를 보여주므로 {@link #publishedAt}은 게시 중이거나 예약한 공지에만 넣는다.
 * {@code NoticeEntity}와 겹치는 컬럼은 Hibernate가 한 컬럼으로 보도록 이름을 똑같이 적는다.
 */
@Getter
@Entity
@Table(name = "notices")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminNotice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    @Enumerated(EnumType.STRING)
    private NoticeCategory category;

    /** 본문을 아직 안 쓴 임시 저장이면 빈 문자열 */
    @Column(columnDefinition = "TEXT")
    private String content;

    private String linkLabel;

    private String linkUrl;

    @ElementCollection
    @CollectionTable(name = "notice_attachments", joinColumns = @JoinColumn(name = "notice_id"))
    @OrderColumn(name = "attachment_order")
    @Column(name = "file_id")
    private List<Long> attachmentIds = new ArrayList<>();

    private boolean pinned;

    @Enumerated(EnumType.STRING)
    private NoticeStatus status;

    /** 회원에게 보이기 시작하는 시각. 게시 중이면 게시 시각, 예약이면 예약 시각, 그 밖에는 null */
    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    /** 예약일 때만 */
    private OffsetDateTime scheduledAt;

    /** 숨기거나 삭제한 동안 보관하는 원래 게시 시각. 다시 게시하면 이 시각으로 돌아간다 */
    private OffsetDateTime originalPublishedAt;

    /** 등록한 운영자 ID */
    private String createdBy;

    private String createdByName;

    private String idempotencyKey;

    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    private OffsetDateTime deletedAt;

    @Version
    @ColumnDefault("1")
    private long version = 1;

    /** 임시 저장으로 만든다. 게시·예약하려면 이어서 {@link #changeStatus}를 부른다. */
    public static AdminNotice draft(NoticeContent content, String createdBy, String createdByName, String idempotencyKey,
                                    OffsetDateTime now) {
        AdminNotice notice = new AdminNotice();
        notice.status = NoticeStatus.DRAFT;
        notice.createdBy = createdBy;
        notice.createdByName = createdByName;
        notice.idempotencyKey = idempotencyKey;
        notice.createdAt = now;
        notice.edit(content, now);
        return notice;
    }

    public void edit(NoticeContent content, OffsetDateTime now) {
        this.title = content.title();
        this.category = content.category();
        this.content = content.text();
        this.linkLabel = content.linkLabel();
        this.linkUrl = content.linkUrl();
        this.pinned = content.pinned();
        if (!attachmentIds.equals(content.attachmentIds())) {
            attachmentIds.clear();
            attachmentIds.addAll(content.attachmentIds());
        }
        this.updatedAt = now;
    }

    /** @param scheduledAt 예약(SCHEDULED)할 때의 예약 시각. 다른 상태로 바꿀 때는 쓰지 않는다 */
    public void changeStatus(NoticeStatus next, OffsetDateTime scheduledAt, OffsetDateTime now) {
        if (status == NoticeStatus.PUBLISHED) {
            originalPublishedAt = publishedAt;
        }
        switch (next) {
            case DRAFT, HIDDEN -> publishedAt = null;
            case SCHEDULED -> publishedAt = scheduledAt;
            case PUBLISHED -> {
                publishedAt = originalPublishedAt == null ? now : originalPublishedAt;
                originalPublishedAt = null;
            }
        }
        this.scheduledAt = next == NoticeStatus.SCHEDULED ? scheduledAt : null;
        this.status = next;
        this.updatedAt = now;
    }

    /** 예약 시각이 된 공지를 게시 중으로 바꾼다. 게시 시각은 예약 시각 그대로다. */
    public void publishAsScheduled() {
        status = NoticeStatus.PUBLISHED;
        scheduledAt = null;
    }

    public void pin(boolean pinned, OffsetDateTime now) {
        this.pinned = pinned;
        this.updatedAt = now;
    }

    public void delete(OffsetDateTime now) {
        if (status == NoticeStatus.PUBLISHED) {
            originalPublishedAt = publishedAt;
        }
        publishedAt = null;
        deletedAt = now;
    }

    public boolean isDue(OffsetDateTime now) {
        return status == NoticeStatus.SCHEDULED && deletedAt == null && !scheduledAt.isAfter(now);
    }

    /** 운영자 화면에 보여줄 게시 시각. 게시한 적이 없으면 null, 숨긴 공지는 원래 게시 시각. */
    public OffsetDateTime shownPublishedAt() {
        return status == NoticeStatus.PUBLISHED ? publishedAt : originalPublishedAt;
    }
}
