package com.example.benefit.domain.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.YearMonth;

/**
 * 회원 계정 (ONB-01). 카카오·네이버 소셜로만 가입하며 (provider + provider_id)로 회원을 식별한다.
 * 상황 입력·동의 같은 회원 데이터는 각 도메인이 member_id로 참조한다.
 */
@Entity
@Table(name = "members", uniqueConstraints =
        @UniqueConstraint(name = "uk_members_provider", columnNames = {"provider", "provider_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SocialProvider provider;

    /** 각 소셜의 회원 고유 ID. */
    @Column(name = "provider_id", nullable = false)
    private String providerId;

    /** 소셜이 준 이메일 또는 가입 때 직접 넣은 알림 수신용 이메일. 없을 수 있다. */
    @Column(length = 320)
    private String email;

    /** 소셜 프로필 이름(닉네임). 없을 수 있다. */
    @Column(length = 100)
    private String name;

    /** YYYY-MM. 만 14세 확인용이며 상황 입력 BASIC 단계와 공유한다. */
    @Column(name = "birth_year_month", nullable = false, length = 7)
    private String birthYearMonth;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MemberStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberRole role;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private Member(SocialProvider provider, String providerId, String email, String name,
                   YearMonth birthYearMonth, Instant now) {
        this.provider = provider;
        this.providerId = providerId;
        this.email = email;
        this.name = name;
        this.birthYearMonth = birthYearMonth.toString();
        this.status = MemberStatus.ACTIVE;
        this.role = MemberRole.USER;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Member socialSignup(SocialProvider provider, String providerId, String email, String name,
                                      YearMonth birthYearMonth, Instant now) {
        return new Member(provider, providerId, email, name, birthYearMonth, now);
    }

    public YearMonth birthYearMonth() {
        return YearMonth.parse(birthYearMonth);
    }

    public boolean isActive() {
        return status == MemberStatus.ACTIVE;
    }
}
