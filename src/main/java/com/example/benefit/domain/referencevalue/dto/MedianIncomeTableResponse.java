package com.example.benefit.domain.referencevalue.dto;

import java.time.LocalDate;
import java.util.List;

public record MedianIncomeTableResponse(List<YearTable> years, ReferenceSource source) {

    public record YearTable(int year, LocalDate effectiveFrom, List<Row> rows) {
    }

    /**
     * @param amount 기준중위소득(원/월)
     */
    public record Row(int householdSize, long amount) {
    }
}
