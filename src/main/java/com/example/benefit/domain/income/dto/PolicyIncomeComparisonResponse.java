package com.example.benefit.domain.income.dto;

import com.example.benefit.common.enums.UnknownReason;
import java.math.BigDecimal;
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

    /**
     * @param display 내 값("월 320만 원", "학자금 지원구간 라구간")
     * @param ratio   기준중위소득 대비 비율(%, 소수 첫째 자리). 중위소득 기준이 아니거나 기준값이 없으면 null.
     *                구간 입력은 가운데 값(상한 없는 구간은 하한)으로 계산한다
     */
    public record MyValue(IncomeBasisType basisType, String display, BigDecimal ratio) {
    }
}
