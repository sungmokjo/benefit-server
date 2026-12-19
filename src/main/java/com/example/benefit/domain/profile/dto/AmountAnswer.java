package com.example.benefit.domain.profile.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 금액 응답(ONB-03). 정확한 금액, 구간, 모름, 응답 안 함 중 하나다.
 *
 * @param amount mode=AMOUNT일 때 금액(원)
 * @param min    mode=RANGE일 때 하한(원)
 * @param max    mode=RANGE일 때 상한(원)
 */
public record AmountAnswer(@NotNull Mode mode, Long amount, Long min, Long max) {

    public enum Mode {
        AMOUNT, RANGE, UNKNOWN, DECLINED
    }

    public static AmountAnswer exact(long amount) {
        return new AmountAnswer(Mode.AMOUNT, amount, null, null);
    }

    public static AmountAnswer range(long min, long max) {
        return new AmountAnswer(Mode.RANGE, null, min, max);
    }

    public static AmountAnswer of(Mode mode) {
        return new AmountAnswer(mode, null, null, null);
    }
}
