package com.example.benefit.domain.consent.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 동의 이력 한 행. 항목별 가장 최근 행이 현재 상태다. 덮어쓰지 않고 쌓기만 한다. */
@Getter
@Entity
@Table(name = "consents")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Consent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long memberId;

    @Enumerated(EnumType.STRING)
    private ConsentType consentType;

    private LocalDate version;

    private boolean agreed;

    private LocalDateTime createdAt;

    public static Consent of(Long memberId, ConsentType consentType, LocalDate version, boolean agreed, LocalDateTime at) {
        Consent consent = new Consent();
        consent.memberId = memberId;
        consent.consentType = consentType;
        consent.version = version;
        consent.agreed = agreed;
        consent.createdAt = at;
        return consent;
    }
}
