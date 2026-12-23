package com.example.benefit.domain.consent.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 동의 항목의 한 버전. collectedItems는 '|' 구분. 운영 설정값이라 읽기만 한다. */
@Getter
@Entity
@Table(name = "consent_terms")
@IdClass(ConsentTerm.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsentTerm {

    @Id
    @Enumerated(EnumType.STRING)
    private ConsentType consentType;

    @Id
    private LocalDate version;

    private String title;

    private boolean mandatory;

    private String summary;

    private String purpose;

    private String collectedItems;

    private String retention;

    private LocalDate effectiveFrom;

    public List<String> collectedItemList() {
        if (collectedItems == null || collectedItems.isBlank()) {
            return List.of();
        }
        return Arrays.stream(collectedItems.split("\\|")).map(String::strip).filter(item -> !item.isEmpty()).toList();
    }

    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {

        private ConsentType consentType;

        private LocalDate version;
    }
}
