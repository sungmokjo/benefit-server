package com.example.benefit.domain.referencevalue.entity;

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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 판정 기준값(INC-03). 출처·고시일·적용 기간과 함께 등록하고, 등록자와 다른 운영자가 승인해야 쓴다.
 */
@Getter
@Entity
@Table(name = "reference_values")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReferenceValue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private ReferenceType refType;
    @Column(name = "base_year")
    private int year;
    @Enumerated(EnumType.STRING)
    private ReferenceStatus status;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;
    private String sourceUrl;
    private LocalDate announcedAt;
    private String createdBy;
    private LocalDateTime createdAt;
    private String approvedBy;
    private LocalDateTime approvedAt;

    @ElementCollection
    @CollectionTable(name = "reference_value_rows", joinColumns = @JoinColumn(name = "reference_id"))
    @OrderColumn(name = "row_order")
    private List<ReferenceValueRow> rows = new ArrayList<>();

    public static ReferenceValue draft(ReferenceType refType, int year, List<ReferenceValueRow> rows,
                                       LocalDate effectiveFrom, LocalDate effectiveTo, String sourceUrl,
                                       LocalDate announcedAt, String createdBy, LocalDateTime now) {
        ReferenceValue value = new ReferenceValue();
        value.refType = refType;
        value.year = year;
        value.status = ReferenceStatus.DRAFT;
        value.rows = new ArrayList<>(rows);
        value.effectiveFrom = effectiveFrom;
        value.effectiveTo = effectiveTo;
        value.sourceUrl = sourceUrl;
        value.announcedAt = announcedAt;
        value.createdBy = createdBy;
        value.createdAt = now;
        return value;
    }

    public boolean isActive() {
        return status == ReferenceStatus.ACTIVE;
    }

    public boolean isEffectiveOn(LocalDate date) {
        return !date.isBefore(effectiveFrom) && !date.isAfter(effectiveTo);
    }

    public boolean overlaps(LocalDate from, LocalDate to) {
        return !from.isAfter(effectiveTo) && !to.isBefore(effectiveFrom);
    }

    /** 가구원 수별 금액(구간 없는 행). 등록되지 않았으면 비어 있다. */
    public Optional<Long> amountFor(int householdSize) {
        return rows.stream()
                .filter(row -> row.bracket() == null && row.householdSize() == householdSize)
                .map(ReferenceValueRow::amount)
                .findFirst();
    }

    public List<ReferenceValueRow> getRows() {
        return List.copyOf(rows);
    }
}
