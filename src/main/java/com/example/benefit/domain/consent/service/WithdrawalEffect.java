package com.example.benefit.domain.consent.service;

import java.util.List;

/** 선택 동의를 철회했을 때 실제로 일어난 일. */
public record WithdrawalEffect(List<String> purgedFields, int cancelledNotifications) {

    public static final WithdrawalEffect NONE = new WithdrawalEffect(List.of(), 0);

    public WithdrawalEffect {
        purgedFields = List.copyOf(purgedFields);
    }
}
