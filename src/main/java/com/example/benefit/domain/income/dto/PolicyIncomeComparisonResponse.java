package com.example.benefit.domain.income.dto;

import com.example.benefit.common.enums.UnknownReason;
import java.util.List;

/** API-033 정책별 소득 기준 대조. */
public record PolicyIncomeComparisonResponse(List<Item> items) {

    /**
     * @param myValue  대조에 쓴 내 값. 값이 없으면 null
     * @param sentence 결과 문장(단정 표현 없이)
     * @param guide    다음 행동 안내. 없으면 null
     */
    public record Item(
            Long policyId,
            String name,
            IncomeBasisType basisType,
            String basisLabel,
            String criterionText,
            MyValue myValue,
            IncomeCheckResult result,
            UnknownReason unknownReason,
            String sentence,
            String guide,
            String sourceExcerpt,
            String sourceUrl
    ) {
    }

    public record MyValue(IncomeBasisType basisType, String display) {
    }
}
