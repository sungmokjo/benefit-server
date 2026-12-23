package com.example.benefit.domain.referencevalue.dto;

import java.time.LocalDate;
import java.util.List;

public record MedianIncomeTableResponse(List<YearTable> years, ReferenceSource source) {

    public record YearTable(int year, LocalDate effectiveFrom, List<Row> rows) {
    }

    /**
     * @param amount     기준중위소득(원/월)
     * @param halfAmount 50% 금액. 고시표 값이 등록돼 있으면 그 값(단순 반올림과 1원 다를 수 있다), 없으면 반올림한 값
     */
    public record Row(int householdSize, long amount, long halfAmount) {
    }
}
