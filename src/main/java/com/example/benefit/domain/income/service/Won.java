package com.example.benefit.domain.income.service;

import java.math.BigDecimal;
import java.text.DecimalFormat;

/** 화면용 금액·비율 표기. */
final class Won {

    private Won() {
    }

    /** 3200000 → "320만 원", 3205000 → "3,205,000원". */
    static String format(long amount) {
        if (amount != 0 && amount % 10_000 == 0) {
            return new DecimalFormat("#,###").format(amount / 10_000) + "만 원";
        }
        return new DecimalFormat("#,##0").format(amount) + "원";
    }

    static String monthly(IncomeAmount amount) {
        if (amount.exact()) {
            return "월 " + format(amount.min());
        }
        if (amount.openEnded()) {
            return "월 " + format(amount.min()) + " 이상";
        }
        return "월 " + format(amount.min()).replace(" 원", "").replace("원", "") + "~" + format(amount.max());
    }

    /** 100.0 → "100", 72.50 → "72.5". */
    static String percent(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}
