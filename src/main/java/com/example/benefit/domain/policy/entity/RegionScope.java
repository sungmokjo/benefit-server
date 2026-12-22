package com.example.benefit.domain.policy.entity;

/** 정책의 대상 지역 범위. 수집(DAT-01)이 원천의 지역 정보로 정한다. */
public enum RegionScope {
    /** 전국 */
    NATIONWIDE,
    /** 지역 한정(대상 지역은 policy_regions) */
    LOCAL
}
