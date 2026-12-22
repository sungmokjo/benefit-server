package com.example.benefit.domain.referencevalue.dto;

import java.time.LocalDate;

/**
 * 가구원 수 하나에 적용할 기준중위소득.
 *
 * @param amount  기준중위소득(원/월)
 * @param current 오늘 적용 중인 기준이면 true
 */
public record MedianIncome(int year, LocalDate effectiveFrom, int householdSize, long amount,
                           boolean current, String sourceUrl) {
}
