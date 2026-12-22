package com.example.benefit.domain.income.dto;

import com.example.benefit.domain.referencevalue.dto.ReferenceSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @param results          연도별 계산 결과. 기준 연도를 주지 않으면 적용 중인 연도와 고시된 다음 연도,
 *                         주면 그 연도를 맨 앞에 두고 적용 중·고시된 연도 중 나머지를 뒤에 붙인다(화면의 'N년 기준으로는')
 * @param yearChangeNotice 다음 연도 기준 예고(없으면 null)
 */
public record IncomeRatioResponse(List<Result> results, String notice, String yearChangeNotice, ReferenceSource source) {

    /**
     * @param medianIncome  적용한 기준중위소득(원/월)
     * @param appliedIncome 비율 계산에 쓴 월소득: 금액은 그대로, 구간은 가운데 값, 상한 없는 구간은 하한
     * @param ratio         appliedIncome ÷ medianIncome × 100, 소수 첫째 자리 반올림
     * @param ratioMin      구간 입력일 때 하한 비율. 금액 입력이면 null
     * @param ratioMax      구간 입력일 때 상한 비율. 금액 입력이거나 상한 없는 구간이면 null
     * @param bandPercent   appliedIncome이 드는 기준중위소득 구간(30·40·50·60·70·80·90·100·120·150·180·200% 이하).
     *                      200% 초과면 null
     * @param bandLabel     "150% 이하" / "200% 초과"
     * @param jaBracket     정부24 중위소득 구간(JA 코드). 구간 입력이 두 구간에 걸치면 null
     * @param current       오늘 적용 중인 기준이면 true
     */
    public record Result(
            int year,
            LocalDate effectiveFrom,
            int householdSize,
            long medianIncome,
            long appliedIncome,
            BigDecimal ratio,
            BigDecimal ratioMin,
            BigDecimal ratioMax,
            Integer bandPercent,
            String bandLabel,
            JaIncomeBracket jaBracket,
            String jaBracketLabel,
            boolean current) {
    }
}
