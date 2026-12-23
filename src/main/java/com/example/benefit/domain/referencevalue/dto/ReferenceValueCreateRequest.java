package com.example.benefit.domain.referencevalue.dto;

import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;

/**
 * API-077 기준값 등록 요청. 출처 URL·고시일·적용 기간은 근거라 빠지면 400이 아니라 422(EVIDENCE_REQUIRED)로 돌려준다.
 */
public record ReferenceValueCreateRequest(
        @NotNull ReferenceType refType,
        @NotNull @Min(2000) @Max(2100) Integer year,
        @NotEmpty List<@Valid @NotNull RowRequest> rows,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        String sourceUrl,
        LocalDate announcedAt) {

    /**
     * @param bracket    학자금 지원구간 경곗값(KOSAF_BRACKET_BOUNDARY)일 때만 넣는다
     * @param halfAmount 기준중위소득 고시표의 50% 금액(선택). 기준액의 절반과 1원 안쪽이어야 한다
     */
    public record RowRequest(
            @NotNull @Min(1) @Max(10) Integer householdSize,
            KosafBracket bracket,
            @NotNull @Positive Long amount,
            @Positive Long halfAmount) {
    }
}
