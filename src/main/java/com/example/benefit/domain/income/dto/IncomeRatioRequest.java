package com.example.benefit.domain.income.dto;

import com.example.benefit.domain.profile.dto.AmountAnswer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * API-030 요청. 소득은 로그·캐시에 남지 않게 쿼리가 아니라 Body로 받고, 저장하지 않는다.
 *
 * @param householdSize 가구원 수 1~10
 * @param monthlyIncome 가구 월평균 소득(세전). AMOUNT 또는 RANGE
 * @param year          기준 연도. 없으면 오늘 적용 연도(+고시된 다음 연도)
 */
public record IncomeRatioRequest(
        @NotNull Integer householdSize,
        @NotNull @Valid AmountAnswer monthlyIncome,
        Integer year) {
}
