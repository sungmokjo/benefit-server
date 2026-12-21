package com.example.benefit.domain.applicationguide.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 시군구별 관할 기관(주민센터 등). 운영 설정값이라 읽기만 한다. */
@Getter
@Entity
@Table(name = "regional_agencies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RegionalAgency {

    @Id
    private Long id;

    private String agencyType;

    private String sigunguCode;

    private String name;

    private String contact;

    private String address;
}
