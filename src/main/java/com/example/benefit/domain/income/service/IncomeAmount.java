package com.example.benefit.domain.income.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import java.util.List;
import java.util.Optional;

/**
 * 비율 계산에 쓰는 가구 월소득. 정확한 금액이면 exact이고 min == max다.
 */
public record IncomeAmount(boolean exact, long min, long max) {

    private static final String FIELD = "monthlyIncome";

    /** 상한 없는 구간('800만 원 이상')의 max. */
    public static final long NO_UPPER_BOUND = Long.MAX_VALUE;

    /** 상한 없는 구간이면 true. */
    public boolean openEnded() {
        return !exact && max == NO_UPPER_BOUND;
    }

    /** 비율 계산에 쓰는 한 값: 금액은 그대로, 구간은 가운데 값, 상한 없는 구간은 하한(소득 분석 화면과 같다). */
    public long applied() {
        if (exact || openEnded()) {
            return min;
        }
        return min + (max - min) / 2;
    }

    /** 요청 값 검증. 계산할 수 없는 값이면 400. 구간의 max가 없으면 상한 없는 구간이다. */
    static IncomeAmount fromRequest(AmountAnswer answer) {
        return switch (answer.mode()) {
            case AMOUNT -> {
                long amount = nonNegative(required(answer.amount(), "amount"), "amount");
                yield new IncomeAmount(true, amount, amount);
            }
            case RANGE -> {
                long min = nonNegative(required(answer.min(), "min"), "min");
                if (answer.max() == null) {
                    yield new IncomeAmount(false, min, NO_UPPER_BOUND);
                }
                long max = nonNegative(answer.max(), "max");
                if (min > max) {
                    throw ApiException.invalidField(FIELD + ".max", FieldErrorReason.RANGE,
                            "구간의 최댓값은 최솟값보다 작을 수 없어요");
                }
                yield new IncomeAmount(false, min, max);
            }
            case UNKNOWN, DECLINED -> throw ApiException.invalidField(FIELD + ".mode", FieldErrorReason.FORMAT,
                    "소득을 금액이나 구간으로 입력해 주세요");
        };
    }

    /** 저장된 프로필 값. 모름·응답 안 함이거나 계산할 수 없는 값이면 비어 있다. */
    public static Optional<IncomeAmount> fromProfile(AmountAnswer answer) {
        if (answer == null || answer.mode() == null) {
            return Optional.empty();
        }
        return switch (answer.mode()) {
            case AMOUNT -> answer.amount() != null && answer.amount() >= 0
                    ? Optional.of(new IncomeAmount(true, answer.amount(), answer.amount()))
                    : Optional.empty();
            case RANGE -> answer.min() != null && answer.min() >= 0 && (answer.max() == null || answer.min() <= answer.max())
                    ? Optional.of(new IncomeAmount(false, answer.min(), answer.max() == null ? NO_UPPER_BOUND : answer.max()))
                    : Optional.empty();
            case UNKNOWN, DECLINED -> Optional.empty();
        };
    }

    private static long required(Long value, String name) {
        if (value == null) {
            throw ApiException.invalidField(FIELD + "." + name, FieldErrorReason.REQUIRED, "필수 입력값이에요");
        }
        return value;
    }

    private static long nonNegative(long value, String name) {
        if (value < 0) {
            throw new ApiException(ErrorCode.NEGATIVE_INCOME, List.of(new ApiException.FieldError(
                    FIELD + "." + name, FieldErrorReason.RANGE, ErrorCode.NEGATIVE_INCOME.userMessage())));
        }
        return value;
    }
}
