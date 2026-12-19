package com.example.benefit.domain.income.dto;

import java.math.BigInteger;

/**
 * 정부24 중위소득 구간(JA 코드 구간). 경계는 반올림한 비율이 아니라 실제 금액으로 비교한다.
 */
public enum JaIncomeBracket {

    UNDER_50(50, "0~50%"),
    FROM_51_TO_75(75, "51~75%"),
    FROM_76_TO_100(100, "76~100%"),
    FROM_101_TO_200(200, "101~200%"),
    OVER_200(null, "200% 초과");

    private static final BigInteger HUNDRED = BigInteger.valueOf(100);

    /** 이 구간의 상한(%, 포함). 마지막 구간은 null */
    private final Integer upperPercent;
    private final String label;

    JaIncomeBracket(Integer upperPercent, String label) {
        this.upperPercent = upperPercent;
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 소득 × 100 ≤ 기준액 × 상한%인 첫 구간. */
    public static JaIncomeBracket of(long income, long medianIncome) {
        BigInteger scaledIncome = BigInteger.valueOf(income).multiply(HUNDRED);
        for (JaIncomeBracket bracket : values()) {
            if (bracket.upperPercent == null) {
                return bracket;
            }
            BigInteger limit = BigInteger.valueOf(medianIncome).multiply(BigInteger.valueOf(bracket.upperPercent));
            if (scaledIncome.compareTo(limit) <= 0) {
                return bracket;
            }
        }
        return OVER_200;
    }
}
