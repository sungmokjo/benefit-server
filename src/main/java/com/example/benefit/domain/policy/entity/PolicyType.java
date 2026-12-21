package com.example.benefit.domain.policy.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 정책 유형. 원천의 '지원유형' 필드를 우선 쓴다(DAT-01). */
@Getter
@RequiredArgsConstructor
public enum PolicyType {
    CASH("현금"),
    VOUCHER("바우처"),
    LOAN("대출"),
    REDUCTION("감면"),
    SERVICE("서비스"),
    SCHOLARSHIP("장학금");

    private final String label;
}
