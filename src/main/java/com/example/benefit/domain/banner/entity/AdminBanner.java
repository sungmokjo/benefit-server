package com.example.benefit.domain.banner.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * 운영자가 관리하는 배너(ADM-04). 공개 API(API-122)가 읽는 {@code banners} 테이블을 같이 쓴다.
 * {@code BannerEntity}와 겹치는 컬럼은 Hibernate가 한 컬럼으로 보도록 이름을 똑같이 적는다.
 */
@Getter
@Entity
@Table(name = "banners")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminBanner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    /** 올린 이미지. 파일을 올리지 않고 넣은 배너면 null */
    private Long imageFileId;

    /** 이미지를 여는 주소 */
    @Column(name = "image_url")
    private String imageUrl;

    private String altText;

    @Column(name = "link_url")
    private String linkUrl;

    @Column(name = "start_at")
    private OffsetDateTime startsAt;

    @Column(name = "end_at")
    private OffsetDateTime endsAt;

    @Column(name = "active")
    private boolean visible;

    @Column(name = "sort_order")
    private int sortOrder;

    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @Version
    @ColumnDefault("1")
    private long version = 1;

    public static AdminBanner create(BannerContent content, OffsetDateTime now) {
        AdminBanner banner = new AdminBanner();
        banner.createdAt = now;
        banner.edit(content, now);
        return banner;
    }

    public void edit(BannerContent content, OffsetDateTime now) {
        this.title = content.title();
        this.imageFileId = content.imageFileId();
        this.imageUrl = "/api/v1/files/" + content.imageFileId();
        this.altText = content.altText();
        this.linkUrl = content.linkUrl();
        this.startsAt = content.startsAt();
        this.endsAt = content.endsAt();
        this.visible = content.visible();
        this.sortOrder = content.sortOrder();
        this.updatedAt = now;
    }
}
