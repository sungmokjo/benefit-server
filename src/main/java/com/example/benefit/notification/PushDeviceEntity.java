package com.example.benefit.notification;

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
 * 앱 푸시 기기 (API-056). 테이블 {@code push_devices}. 푸시 토큰은 기기마다 유일하다.
 */
@Entity
@Table(name = "push_devices")
public class PushDeviceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PushPlatform platform;

    @Column(name = "push_token", nullable = false, unique = true, length = 512)
    private String pushToken;

    @Column(name = "app_version", length = 30)
    private String appVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PushDeviceEntity() {
    }

    private PushDeviceEntity(Long memberId, PushPlatform platform, String pushToken, String appVersion) {
        this.memberId = memberId;
        this.platform = platform;
        this.pushToken = pushToken;
        this.appVersion = appVersion;
    }

    public static PushDeviceEntity create(Long memberId, PushPlatform platform, String pushToken, String appVersion) {
        return new PushDeviceEntity(memberId, platform, pushToken, appVersion);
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

    /** 같은 토큰으로 다시 등록하면 갱신만 한다(기기에서 다른 회원으로 로그인한 경우 소유자도 바뀐다). */
    public void refresh(Long memberId, PushPlatform platform, String appVersion) {
        this.memberId = memberId;
        this.platform = platform;
        this.appVersion = appVersion;
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public PushPlatform getPlatform() {
        return platform;
    }

    public String getPushToken() {
        return pushToken;
    }

    public String getAppVersion() {
        return appVersion;
    }
}
