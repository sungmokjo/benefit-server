package com.example.benefit.domain.referencevalue.dto;

import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import com.example.benefit.domain.referencevalue.entity.ReferenceValue;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 기준값 상세(운영자). 승인하기 전에 금액을 확인할 수 있게 등록한 행을 모두 준다.
 */
public record ReferenceValueDetailResponse(
        Long referenceId,
        ReferenceType refType,
        int year,
        ReferenceStatus status,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        List<Row> rows,
        String sourceUrl,
        LocalDate announcedAt,
        String createdBy,
        String createdByName,
        OffsetDateTime createdAt,
        String approvedBy,
        String approvedByName,
        OffsetDateTime approvedAt) {

    /**
     * @param bracket    학자금 지원구간. 기준중위소득이면 null
     * @param amount     금액(원/월)
     * @param halfAmount 고시표의 50% 금액. 등록하지 않았으면 null
     */
    public record Row(int householdSize, KosafBracket bracket, long amount, Long halfAmount) {
    }

    public static ReferenceValueDetailResponse from(ReferenceValue value, String createdByName, String approvedByName) {
        List<Row> rows = value.getRows().stream()
                .map(row -> new Row(row.householdSize(), row.bracket(), row.amount(), row.halfAmount()))
                .toList();
        return new ReferenceValueDetailResponse(value.getId(), value.getRefType(), value.getYear(), value.getStatus(),
                value.getEffectiveFrom(), value.getEffectiveTo(), rows, value.getSourceUrl(), value.getAnnouncedAt(),
                value.getCreatedBy(), createdByName, KoreanTime.toOffset(value.getCreatedAt()),
                value.getApprovedBy(), approvedByName, KoreanTime.toOffset(value.getApprovedAt()));
    }
}
