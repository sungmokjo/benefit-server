package com.example.benefit.domain.income.dto;

import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * API-033 입력값으로 대조(소득 분석 화면의 '다시 계산'). 소득은 로그·캐시에 남지 않게 Body로 받고 저장하지 않는다.
 * 넣지 않은 값은 프로필 값을 쓴다.
 *
 * @param policyIds     대조할 정책(최대 20개). 없으면 관심 정책
 * @param householdSize 가구원 수 1~10
 * @param monthlyIncome 가구 월평균 소득(세전). AMOUNT 또는 RANGE(상한 없는 구간은 max 없이)
 * @param year          기준중위소득 연도. 없으면 오늘 적용 중인 기준
 * @param kosafBracket  통지받은 학자금 지원구간(2027학년도부터 가~마구간)
 */
public record PolicyIncomeComparisonRequest(
        @Size(max = 20) List<@NotNull @Positive Long> policyIds,
        Integer householdSize,
        @Valid AmountAnswer monthlyIncome,
        Integer year,
        KosafBracket kosafBracket) {
}
