package com.example.benefit.domain.income.service;

import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.global.error.BusinessException;
import com.example.benefit.global.error.ErrorCode;
import com.example.benefit.global.error.FieldErrorDetail;
import java.util.List;
import java.util.Optional;

/**
 * 비율 계산에 쓰는 가구 월소득. 정확한 금액이면 exact이고 min == max다.
 */
record IncomeAmount(boolean exact, long min, long max) {

    private static final String FIELD = "monthlyIncome";

    /** 요청 값 검증. 계산할 수 없는 값이면 400. */
    static IncomeAmount fromRequest(AmountAnswer answer) {
        return switch (answer.mode()) {
            case AMOUNT -> {
                long amount = nonNegative(required(answer.amount(), "amount"), "amount");
                yield new IncomeAmount(true, amount, amount);
            }
            case RANGE -> {
                long min = nonNegative(required(answer.min(), "min"), "min");
                long max = nonNegative(required(answer.max(), "max"), "max");
                if (min > max) {
                    throw BusinessException.invalidField(FIELD + ".max", FieldErrorDetail.RANGE,
                            "구간의 최댓값은 최솟값보다 작을 수 없어요");
                }
                yield new IncomeAmount(false, min, max);
            }
            case UNKNOWN, DECLINED -> throw BusinessException.invalidField(FIELD + ".mode", FieldErrorDetail.FORMAT,
                    "소득을 금액이나 구간으로 입력해 주세요");
        };
    }

    /** 저장된 프로필 값. 모름·응답 안 함이거나 계산할 수 없는 값이면 비어 있다. */
    static Optional<IncomeAmount> fromProfile(AmountAnswer answer) {
        if (answer == null || answer.mode() == null) {
            return Optional.empty();
        }
        return switch (answer.mode()) {
            case AMOUNT -> answer.amount() != null && answer.amount() >= 0
                    ? Optional.of(new IncomeAmount(true, answer.amount(), answer.amount()))
                    : Optional.empty();
            case RANGE -> answer.min() != null && answer.max() != null && answer.min() >= 0 && answer.min() <= answer.max()
                    ? Optional.of(new IncomeAmount(false, answer.min(), answer.max()))
                    : Optional.empty();
            case UNKNOWN, DECLINED -> Optional.empty();
        };
    }

    private static long required(Long value, String name) {
        if (value == null) {
            throw BusinessException.invalidField(FIELD + "." + name, FieldErrorDetail.REQUIRED, "필수 입력값이에요");
        }
        return value;
    }

    private static long nonNegative(long value, String name) {
        if (value < 0) {
            throw new BusinessException(ErrorCode.NEGATIVE_INCOME, List.of(new FieldErrorDetail(
                    FIELD + "." + name, FieldErrorDetail.RANGE, ErrorCode.NEGATIVE_INCOME.getUserMessage())));
        }
        return value;
    }
}
