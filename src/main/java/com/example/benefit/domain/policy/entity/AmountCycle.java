package com.example.benefit.domain.policy.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 지원 금액 주기. 주기가 다르면 금액을 직접 비교하지 않는다. */
@Getter
@RequiredArgsConstructor
public enum AmountCycle {
    MONTHLY("월"),
    YEARLY("연"),
    ONCE("1회");

    private final String label;
}
