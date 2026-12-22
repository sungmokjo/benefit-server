package com.example.benefit.domain.consent.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 동의 항목의 한 버전. 운영 설정값이라 읽기만 한다.
 * 수집 항목·목적·보유 기간 표는 collectedItems·purpose·retention을 '|'로 나눈 같은 순서의 행이다
 * (목적·보유 기간이 하나면 모든 행에 같다). summary는 체크 항목 아래 한 줄 안내다.
 */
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

    /** 화면에 보여줄 버전(예: "1.0"). */
    private String versionLabel;

    /** 본문 첫 줄(LEAD는 MySQL 예약어라 lead_text). */
    private String leadText;

    /** 본문 아래 안내 상자 제목·내용. */
    private String noticeTitle;

    private String noticeBody;

    /** 수집 항목·목적·보유 기간 표. 수집 항목이 없으면 빈 목록. */
    public List<TableRow> rows() {
        List<String> items = split(collectedItems);
        List<String> purposes = split(purpose);
        List<String> retentions = split(retention);
        List<TableRow> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            rows.add(new TableRow(items.get(i), cell(purposes, i), cell(retentions, i)));
        }
        return rows;
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split("\\|")).map(String::strip).filter(item -> !item.isEmpty()).toList();
    }

    private static String cell(List<String> values, int index) {
        if (values.isEmpty()) {
            return null;
        }
        if (values.size() == 1) {
            return values.getFirst();
        }
        return index < values.size() ? values.get(index) : null;
    }

    public record TableRow(String items, String purpose, String retention) {
    }

    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {

        private ConsentType consentType;

        private LocalDate version;
    }
}
