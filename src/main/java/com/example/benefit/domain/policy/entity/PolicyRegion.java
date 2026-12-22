package com.example.benefit.domain.policy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 정책의 대상 지역 하나(policy_regions). 수집(DAT-01)이 채우고 이 서비스에서는 읽기만 한다. */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyRegion {

    /**
     * 법정동 코드 앞자리: 시도 2자리(11 서울) 또는 시군구 5자리(11440 마포구). 이 코드로 시작하는 곳에 사는 사람이 대상이다.
     * 원천이 시군구 이름만 주면 시도 코드다(이름에 시군구가 붙는다).
     */
    @Column(name = "region_code")
    private String code;

    /** 화면 이름(서울특별시, 서울특별시 마포구) */
    @Column(name = "region_name")
    private String name;
}
