package com.example.benefit.domain.income.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.domain.income.dto.IncomeRatioRequest;
import com.example.benefit.domain.income.dto.IncomeRatioResponse.Result;
import com.example.benefit.domain.income.dto.IncomeRatioResponse;
import com.example.benefit.domain.income.dto.JaIncomeBracket;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.domain.referencevalue.dto.MedianIncome;
import com.example.benefit.domain.referencevalue.dto.ReferenceSource;
import com.example.benefit.domain.referencevalue.service.MedianIncomeService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 기준중위소득 대비 소득 비율(INC-01, API-030·031). 단순 월소득 기준이며 소득인정액은 계산하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IncomeRatioService {

    static final String NOTICE = "이 값은 단순 월소득 기준이에요. 재산을 소득으로 환산해 더하는 '소득인정액'과는 다를 수 있어요.";
    static final int MIN_HOUSEHOLD_SIZE = 1;
    static final int MAX_HOUSEHOLD_SIZE = 10;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final MedianIncomeService medianIncomeService;
    private final MemberProfileReader memberProfileReader;

    /** API-030 입력값으로 계산한다. 입력값은 저장하지 않는다. */
    public IncomeRatioResponse calculate(IncomeRatioRequest request) {
        int householdSize = request.householdSize();
        if (householdSize < MIN_HOUSEHOLD_SIZE || householdSize > MAX_HOUSEHOLD_SIZE) {
            throw ApiException.invalidField("householdSize", FieldErrorReason.RANGE, "가구원 수는 1~10명으로 입력해 주세요");
        }
        return calculate(householdSize, IncomeAmount.fromRequest(request.monthlyIncome()), request.year());
    }

    /** API-031 프로필에 저장된 가구원 수·소득으로 계산한다. */
    public IncomeRatioResponse calculateForMember(Long memberId) {
        MemberProfile profile = memberProfileReader.read(memberId).orElseThrow(IncomeRatioService::notEntered);
        Integer householdSize = profile.householdSize();
        if (householdSize == null || householdSize < MIN_HOUSEHOLD_SIZE || householdSize > MAX_HOUSEHOLD_SIZE) {
            throw notEntered();
        }
        IncomeAmount income = IncomeAmount.fromProfile(profile.monthlyIncome()).orElseThrow(IncomeRatioService::notEntered);
        return calculate(householdSize, income, null);
    }

    private IncomeRatioResponse calculate(int householdSize, IncomeAmount income, Integer year) {
        List<MedianIncome> medianIncomes = year == null
                ? medianIncomeService.currentAndNext(householdSize)
                : List.of(medianIncomeService.forYear(year, householdSize));

        List<Result> results = medianIncomes.stream().map(median -> toResult(income, median)).toList();
        String yearChangeNotice = medianIncomes.stream()
                .filter(median -> !median.current() && year == null)
                .findFirst()
                .map(next -> next.effectiveFrom().getYear() + "년 " + next.effectiveFrom().getMonthValue() + "월부터 기준이 바뀌어요")
                .orElse(null);
        return new IncomeRatioResponse(results, NOTICE, yearChangeNotice,
                ReferenceSource.medianIncome(medianIncomes.getFirst().sourceUrl()));
    }

    private static Result toResult(IncomeAmount income, MedianIncome median) {
        long medianAmount = median.amount();
        JaIncomeBracket minBracket = JaIncomeBracket.of(income.min(), medianAmount);
        JaIncomeBracket maxBracket = JaIncomeBracket.of(income.max(), medianAmount);
        JaIncomeBracket bracket = minBracket == maxBracket ? minBracket : null;

        BigDecimal ratio = income.exact() ? ratio(income.min(), medianAmount) : null;
        BigDecimal ratioMin = income.exact() ? null : ratio(income.min(), medianAmount);
        BigDecimal ratioMax = income.exact() || income.openEnded() ? null : ratio(income.max(), medianAmount);
        return new Result(median.year(), median.effectiveFrom(), median.householdSize(), medianAmount,
                ratio, ratioMin, ratioMax, bracket, bracket == null ? null : bracket.getLabel(), median.current());
    }

    /** 소득 ÷ 기준액 × 100, 소수 첫째 자리 반올림(HALF_UP). */
    static BigDecimal ratio(long income, long medianIncome) {
        return BigDecimal.valueOf(income).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(medianIncome), 1, RoundingMode.HALF_UP);
    }

    private static ApiException notEntered() {
        return new ApiException(ErrorCode.INCOME_NOT_ENTERED);
    }
}
