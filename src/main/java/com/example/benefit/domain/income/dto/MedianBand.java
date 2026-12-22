package com.example.benefit.domain.income.dto;

import java.math.BigInteger;
import java.util.List;

/**
 * 정책 기준에 자주 쓰는 기준중위소득 구간(소득 분석 화면의 'N% 이하'). 경계는 반올림한 비율이 아니라 실제 금액으로 비교한다.
 *
 * @param percent 소득이 드는 가장 낮은 구간(%, 포함). 200% 초과면 null
 * @param label   "150% 이하" / "200% 초과"
 */
public record MedianBand(Integer percent, String label) {

    public static final List<Integer> THRESHOLDS = List.of(30, 40, 50, 60, 70, 80, 90, 100, 120, 150, 180, 200);
    private static final BigInteger HUNDRED = BigInteger.valueOf(100);

    /** 소득 × 100 ≤ 기준액 × N%인 가장 낮은 N. */
    public static MedianBand of(long income, long medianIncome) {
        BigInteger scaledIncome = BigInteger.valueOf(income).multiply(HUNDRED);
        for (int percent : THRESHOLDS) {
            if (scaledIncome.compareTo(BigInteger.valueOf(medianIncome).multiply(BigInteger.valueOf(percent))) <= 0) {
                return new MedianBand(percent, percent + "% 이하");
            }
        }
        return new MedianBand(null, THRESHOLDS.getLast() + "% 초과");
    }
}
