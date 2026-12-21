package com.example.benefit.domain.referencevalue.dto;

import static com.example.benefit.common.time.KoreanTime.toOffset;

import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import com.example.benefit.domain.referencevalue.entity.ReferenceValue;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record ReferenceValueListResponse(List<Item> items) {

    /**
     * @param rows 행(가구원 수별 값) 개수
     */
    public record Item(
            Long referenceId,
            ReferenceType refType,
            int year,
            ReferenceStatus status,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            int rows,
            String sourceUrl,
            LocalDate announcedAt,
            String createdBy,
            OffsetDateTime createdAt,
            String approvedBy,
            OffsetDateTime approvedAt) {

        public static Item from(ReferenceValue value) {
            return new Item(value.getId(), value.getRefType(), value.getYear(), value.getStatus(),
                    value.getEffectiveFrom(), value.getEffectiveTo(), value.getRows().size(), value.getSourceUrl(),
                    value.getAnnouncedAt(), value.getCreatedBy(), toOffset(value.getCreatedAt()),
                    value.getApprovedBy(), toOffset(value.getApprovedAt()));
        }
    }
}
