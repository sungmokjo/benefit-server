package com.example.benefit.domain.income.dto;

import com.example.benefit.domain.referencevalue.dto.ReferenceSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @param results          연도별 계산 결과. 다음 연도 기준이 고시돼 있으면 두 연도를 함께 준다
 * @param yearChangeNotice 다음 연도 기준 예고(없으면 null)
 */
public record IncomeRatioResponse(List<Result> results, String notice, String yearChangeNotice, ReferenceSource source) {

    /**
     * @param medianIncome 적용한 기준중위소득(원/월)
     * @param ratio        비율(%) 소수 첫째 자리 반올림. 구간 입력이면 null
     * @param ratioMin     구간 입력일 때 하한 비율
     * @param ratioMax     구간 입력일 때 상한 비율. 상한 없는 구간이면 null
     * @param jaBracket    중위소득 구간. 구간 입력이 두 구간에 걸치면 null
     * @param current      오늘 적용 중인 기준이면 true
     */
    public record Result(
            int year,
            LocalDate effectiveFrom,
            int householdSize,
            long medianIncome,
            BigDecimal ratio,
            BigDecimal ratioMin,
            BigDecimal ratioMax,
            JaIncomeBracket jaBracket,
            String jaBracketLabel,
            boolean current) {
    }
}
